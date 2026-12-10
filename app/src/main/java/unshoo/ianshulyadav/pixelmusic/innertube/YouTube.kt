/*
 * ArchiveTune (2026)
 * © Chartreux Westia — github.com/ianshulyadav
 * GPL-3.0 License | Contributors: see git history
 * Do not remove or alter this notice. - Per GPL-3.0 Section 4 & Section 5
 */





package unshoo.ianshulyadav.pixelmusic.innertube

import unshoo.ianshulyadav.pixelmusic.innertube.models.AccountInfo
import unshoo.ianshulyadav.pixelmusic.innertube.models.YTItem
import unshoo.ianshulyadav.pixelmusic.innertube.models.AlbumItem
import unshoo.ianshulyadav.pixelmusic.innertube.models.Artist
import unshoo.ianshulyadav.pixelmusic.innertube.models.ArtistItem
import unshoo.ianshulyadav.pixelmusic.innertube.models.BrowseEndpoint
import unshoo.ianshulyadav.pixelmusic.innertube.models.GridRenderer
import unshoo.ianshulyadav.pixelmusic.innertube.models.MediaInfo
import unshoo.ianshulyadav.pixelmusic.innertube.models.MusicResponsiveListItemRenderer
import unshoo.ianshulyadav.pixelmusic.innertube.models.MusicTwoRowItemRenderer
import unshoo.ianshulyadav.pixelmusic.innertube.models.MusicCardShelfRenderer
import unshoo.ianshulyadav.pixelmusic.innertube.models.MusicCarouselShelfRenderer
import unshoo.ianshulyadav.pixelmusic.innertube.models.MusicPlaylistShelfRenderer
import unshoo.ianshulyadav.pixelmusic.innertube.models.MusicShelfRenderer
import unshoo.ianshulyadav.pixelmusic.innertube.models.PlaylistItem
import unshoo.ianshulyadav.pixelmusic.innertube.models.SearchSuggestions
import unshoo.ianshulyadav.pixelmusic.innertube.models.SectionListRenderer
import unshoo.ianshulyadav.pixelmusic.innertube.models.Run
import unshoo.ianshulyadav.pixelmusic.innertube.models.Runs
import unshoo.ianshulyadav.pixelmusic.innertube.models.SongItem
import unshoo.ianshulyadav.pixelmusic.innertube.models.WatchEndpoint
import unshoo.ianshulyadav.pixelmusic.innertube.models.WatchEndpoint.WatchEndpointMusicSupportedConfigs.WatchEndpointMusicConfig.Companion.MUSIC_VIDEO_TYPE_ATV
import unshoo.ianshulyadav.pixelmusic.innertube.models.YouTubeClient
import unshoo.ianshulyadav.pixelmusic.innertube.models.YouTubeClient.Companion.WEB
import unshoo.ianshulyadav.pixelmusic.innertube.models.YouTubeClient.Companion.WEB_REMIX
import unshoo.ianshulyadav.pixelmusic.innertube.models.YouTubeLocale
import unshoo.ianshulyadav.pixelmusic.innertube.models.getContinuation
import unshoo.ianshulyadav.pixelmusic.innertube.models.getItems
import unshoo.ianshulyadav.pixelmusic.innertube.models.oddElements
import unshoo.ianshulyadav.pixelmusic.innertube.models.response.AccountMenuResponse
import unshoo.ianshulyadav.pixelmusic.innertube.models.response.AddItemYouTubePlaylistResponse
import unshoo.ianshulyadav.pixelmusic.innertube.models.response.BrowseResponse
import unshoo.ianshulyadav.pixelmusic.innertube.models.response.CreatePlaylistResponse
import unshoo.ianshulyadav.pixelmusic.innertube.models.response.GetQueueResponse
import unshoo.ianshulyadav.pixelmusic.innertube.models.response.GetSearchSuggestionsResponse
import unshoo.ianshulyadav.pixelmusic.innertube.models.response.GetTranscriptResponse
import unshoo.ianshulyadav.pixelmusic.innertube.models.response.NextResponse
import unshoo.ianshulyadav.pixelmusic.innertube.models.response.PlayerResponse
import unshoo.ianshulyadav.pixelmusic.innertube.models.response.SearchResponse
import unshoo.ianshulyadav.pixelmusic.innertube.pages.AlbumPage
import unshoo.ianshulyadav.pixelmusic.innertube.pages.ArtistItemsContinuationPage
import unshoo.ianshulyadav.pixelmusic.innertube.pages.ArtistItemsPage
import unshoo.ianshulyadav.pixelmusic.innertube.pages.ArtistPage
import unshoo.ianshulyadav.pixelmusic.innertube.pages.ChartsPage
import unshoo.ianshulyadav.pixelmusic.innertube.pages.BrowseResult
import unshoo.ianshulyadav.pixelmusic.innertube.pages.ExplorePage
import unshoo.ianshulyadav.pixelmusic.innertube.pages.HistoryPage
import unshoo.ianshulyadav.pixelmusic.innertube.pages.HomePage
import unshoo.ianshulyadav.pixelmusic.innertube.pages.LibraryContinuationPage
import unshoo.ianshulyadav.pixelmusic.innertube.pages.LibraryPage
import unshoo.ianshulyadav.pixelmusic.innertube.pages.NewReleaseAlbumPage
import unshoo.ianshulyadav.pixelmusic.innertube.pages.NextPage
import unshoo.ianshulyadav.pixelmusic.innertube.pages.NextResult
import unshoo.ianshulyadav.pixelmusic.innertube.pages.PageHelper
import unshoo.ianshulyadav.pixelmusic.innertube.pages.PlaylistContinuationPage
import unshoo.ianshulyadav.pixelmusic.innertube.pages.PlaylistPage
import unshoo.ianshulyadav.pixelmusic.innertube.pages.RelatedPage
import unshoo.ianshulyadav.pixelmusic.innertube.pages.SearchPage
import unshoo.ianshulyadav.pixelmusic.innertube.pages.SearchResult
import unshoo.ianshulyadav.pixelmusic.innertube.pages.SearchSummary
import unshoo.ianshulyadav.pixelmusic.innertube.pages.SearchSuggestionPage
import unshoo.ianshulyadav.pixelmusic.innertube.pages.SearchSummaryPage
import com.unshoo.pixelmusic.utils.potoken.BotGuardTokenGenerator
import io.ktor.client.call.body
import io.ktor.client.plugins.ClientRequestException
import io.ktor.client.statement.bodyAsText
import io.ktor.http.HttpStatusCode

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonPrimitive
import java.net.Proxy
import okhttp3.Dns
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.dnsoverhttps.DnsOverHttps
import kotlin.random.Random

/**
 * Parse useful data with [InnerTube] sending requests.
 * Modified from [ViMusic](https://github.com/vfsfitvnm/ViMusic)
 */
object YouTube {
    private val innerTube = InnerTube()
    private val guestSearch = InnerTube()
    private val accountSearch = InnerTube().apply { useLoginForBrowse = true }
    private val mutableAuthState = MutableStateFlow(PlaybackAuthState.EMPTY)

    val authStateFlow: StateFlow<PlaybackAuthState> = mutableAuthState.asStateFlow()

    var authState: PlaybackAuthState
        get() = mutableAuthState.value
        set(value) {
            val normalized = value.normalized()
            innerTube.applyAuthState(normalized)
            accountSearch.applyAuthState(normalized)
            mutableAuthState.value = normalized
        }

    var locale: YouTubeLocale
        get() = innerTube.locale
        set(value) {
            val oldLocale = innerTube.locale
            if (oldLocale.gl != value.gl || oldLocale.hl != value.hl) {
                visitorData = null
                innerTube.locale = value
                invalidateHomeCache()
            }
        }
    var visitorData: String?
        get() = authState.visitorData
        set(value) {
            authState = authState.copy(visitorData = value)
        }
    var dataSyncId: String?
        get() = authState.dataSyncId
        set(value) {
            authState = authState.copy(dataSyncId = value)
        }
    var cookie: String?
        get() = authState.cookie
        set(value) {
            authState = authState.copy(cookie = value)
        }
    var poToken: String?
        get() = authState.poToken
        set(value) {
            authState = authState.copy(poToken = value)
        }
    var webClientPoTokenEnabled: Boolean
        get() = authState.webClientPoTokenEnabled
        set(value) {
            authState = authState.copy(webClientPoTokenEnabled = value)
        }
    var poTokenGvs: String?
        get() = authState.poTokenGvs
        set(value) {
            authState = authState.copy(poTokenGvs = value)
        }
    var poTokenPlayer: String?
        get() = authState.poTokenPlayer
        set(value) {
            authState = authState.copy(poTokenPlayer = value)
        }
    var proxy: Proxy?
        get() = innerTube.proxy
        set(value) {
            innerTube.proxy = value
            guestSearch.proxy = value
            accountSearch.proxy = value
        }
    var proxyUsername: String?
        get() = innerTube.proxyUsername
        set(value) {
            innerTube.proxyUsername = value
            guestSearch.proxyUsername = value
            accountSearch.proxyUsername = value
        }
    var proxyPassword: String?
        get() = innerTube.proxyPassword
        set(value) {
            innerTube.proxyPassword = value
            guestSearch.proxyPassword = value
            accountSearch.proxyPassword = value
        }
    var dns: Dns
        get() = innerTube.dns
        set(value) {
            innerTube.dns = value
            guestSearch.dns = value
            accountSearch.dns = value
        }
    var streamBypassProxy: Boolean = false
    val streamProxy: Proxy?
        get() = if (streamBypassProxy) null else proxy
    var useLoginForBrowse: Boolean
        get() = innerTube.useLoginForBrowse
        set(value) {
            innerTube.useLoginForBrowse = value
        }
    var personalizedExploreEnabled: Boolean = true
    var personalizedQueueEnabled: Boolean = true

    fun currentPlaybackAuthState(): PlaybackAuthState = authState

    fun createDnsOverHttps(url: String): Dns {
        val bootstrapClient = OkHttpClient.Builder().build()
        return DnsOverHttps.Builder()
            .client(bootstrapClient)
            .url(url.toHttpUrl())
            .build()
    }

    private fun resolvePlayerPoToken(
        client: YouTubeClient,
        explicitPoToken: String?,
        authState: PlaybackAuthState,
    ): String? {
        return authState.resolvePlayerPoToken(
            client = client,
            explicitPoToken = explicitPoToken,
        )
    }

    fun hasLoginCookie(): Boolean {
        return authState.hasLoginCookie
    }

    fun hasPlaybackLoginContext(): Boolean {
        return authState.hasPlaybackLoginContext
    }

    internal fun resolveGvsPoToken(authState: PlaybackAuthState = currentPlaybackAuthState()): String? {
        return authState.resolveGvsPoToken()
    }

    internal fun appendGvsPoToken(
        url: String,
        client: YouTubeClient? = null,
        authState: PlaybackAuthState = currentPlaybackAuthState(),
    ): String {
        val token = authState.resolveGvsPoToken(client) ?: return url
        if (url.contains("pot=")) return url

        val separator = if (url.contains("?")) "&" else "?"
        return "$url${separator}pot=$token"
    }

    suspend fun searchSuggestions(query: String): Result<SearchSuggestions> =
        withLocaleFallback({ it.queries.isEmpty() && it.recommendedItems.isEmpty() }) { requestLocale ->
            fetchSearchSuggestions(query, requestLocale)
        }

    private suspend fun fetchSearchSuggestions(query: String, requestLocale: YouTubeLocale): SearchSuggestions {
        val response = guestSearch.getSearchSuggestions(WEB_REMIX, query, requestLocale)
            .body<GetSearchSuggestionsResponse>()
        return SearchSuggestionPage.fromResponse(response)
    }

    private val continuationLocales = java.util.Collections.synchronizedMap(
        object : LinkedHashMap<String, YouTubeLocale>(32, 0.75f, true) {
            override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, YouTubeLocale>?): Boolean =
                size > 128
        }
    )

    private fun rememberContinuation(token: String?, requestLocale: YouTubeLocale) {
        token?.let { continuationLocales[it] = requestLocale }
    }

    private suspend fun <T> withLocaleFallback(
        isEmpty: (T) -> Boolean,
        fetch: suspend (YouTubeLocale) -> T,
    ): Result<T> {
        val requested = locale
        val first = runCatching { fetch(requested) }
        val failure = first.exceptionOrNull()
        if (failure is CancellationException) throw failure
        if (requested == YouTubeLocale.DEFAULT) return first
        val retry = if (failure is ClientRequestException) {
            failure.response.status == HttpStatusCode.BadRequest ||
                failure.response.status == HttpStatusCode.Forbidden
        } else {
            first.getOrNull()?.let(isEmpty) == true
        }
        if (!retry) return first

        val fallback = runCatching { fetch(YouTubeLocale.DEFAULT) }
        val fallbackFailure = fallback.exceptionOrNull()
        if (fallbackFailure is CancellationException) throw fallbackFailure
        return if (fallback.getOrNull()?.let { !isEmpty(it) } == true) fallback else first
    }

    internal fun searchAccountKey(auth: PlaybackAuthState = authState): String? =
        if (auth.hasLoginCookie) auth.dataSyncId ?: auth.fingerprint else null

    private fun searchContinuationKey(accountKey: String?, token: String): String =
        "search:${accountKey.orEmpty()}:$token"

    @Volatile
    var explicitSearchCountry: String? = null

    private fun searchGl(requestLocale: YouTubeLocale): String? =
        explicitSearchCountry
            ?: if (requestLocale.hl == "zh-TW" || requestLocale.hl == "zh-CN") requestLocale.gl else null

    private fun searchClient(accountKey: String?): InnerTube {
        if (accountKey == null) return guestSearch
        if (searchAccountKey(accountSearch.currentAuthState()) != accountKey) {
            throw CancellationException("YouTube Music search account changed")
        }
        return accountSearch
    }

    suspend fun rawSearchJson(
        query: String? = null,
        params: String? = null,
        continuation: String? = null,
        accountKey: String? = null,
    ): Result<String> = runCatching {
        val requestLocale = locale
        val liveVersion = runCatching { guestSearch.getSearchWebClientVersion() }.getOrNull()
        val client = liveVersion?.let { WEB_REMIX.copy(clientVersion = it) } ?: WEB_REMIX
        searchClient(accountKey).search(
            client = client,
            query = query,
            params = params,
            continuation = continuation,
            requestLocale = requestLocale,
            forceAnonymous = accountKey == null,
            glOverride = searchGl(requestLocale),
        ).bodyAsText()
    }

    suspend fun rawWebSearchJson(
        query: String,
        params: String? = null,
    ): Result<String> = runCatching {
        val requestLocale = locale
        guestSearch.search(
            client = YouTubeClient.WEB,
            query = query,
            params = params,
            requestLocale = requestLocale,
            forceAnonymous = true,
            glOverride = searchGl(requestLocale),
        ).bodyAsText()
    }

    suspend fun searchSummary(
        query: String,
        accountKey: String? = null,
    ): Result<SearchSummaryPage> =
        withLocaleFallback({ it.summaries.isEmpty() }) { requestLocale ->
            searchSummaryInternal(query, requestLocale, accountKey)
        }

    suspend fun search(
        query: String,
        filter: SearchFilter,
        accountKey: String? = null,
    ): Result<SearchResult> =
        withLocaleFallback({ it.items.isEmpty() }) { requestLocale ->
            searchInternal(query, filter.value, requestLocale, accountKey)
        }

    private fun SearchResponse.sections(): List<SectionListRenderer.Content> =
        contents?.tabbedSearchResultsRenderer?.tabs
            ?.firstOrNull { it.tabRenderer.content?.sectionListRenderer != null }
            ?.tabRenderer?.content?.sectionListRenderer?.contents
            ?: contents?.sectionListRenderer?.contents
            ?: emptyList()

    private fun SectionListRenderer.DidYouMeanRenderer.correctedQueryText(): String? =
        didYouMeanEndpoint?.searchEndpoint?.query?.trim()?.takeIf { it.isNotBlank() }
            ?: navigationEndpoint?.searchEndpoint?.query?.trim()?.takeIf { it.isNotBlank() }
            ?: correctedQuery?.runs?.joinToString(separator = "") { it.text }?.trim()?.takeIf { it.isNotBlank() }

    private fun SectionListRenderer.ShowingResultsForRenderer.correctedQueryText(): String? =
        correctedQueryEndpoint?.searchEndpoint?.query?.trim()?.takeIf { it.isNotBlank() }
            ?: correctedQuery?.runs?.joinToString(separator = "") { it.text }?.trim()?.takeIf { it.isNotBlank() }

    private fun extractCorrectedQuery(contents: List<SectionListRenderer.Content>): String? {
        contents.forEach { content ->
            content.didYouMeanRenderer?.correctedQueryText()?.let { return it }
            content.showingResultsForRenderer?.correctedQueryText()?.let { return it }
            content.itemSectionRenderer?.contents?.forEach { item ->
                item.didYouMeanRenderer?.correctedQueryText()?.let { return it }
                item.showingResultsForRenderer?.correctedQueryText()?.let { return it }
            }
        }
        return null
    }

    private fun parseCardShelfItems(
        renderer: MusicCardShelfRenderer,
        primary: YTItem? = SearchSummaryPage.fromMusicCardShelfRenderer(renderer),
    ): List<YTItem> {
        val shelfArtist: Artist? = if (renderer.onTap.browseEndpoint?.isArtistEndpoint == true ||
            renderer.subtitle.runs?.any { it.text.contains("Artist", ignoreCase = true) } == true
        ) {
            val name = renderer.title.runs?.joinToString(separator = "") { it.text }?.trim()
            if (!name.isNullOrBlank()) {
                Artist(
                    name = name,
                    id = renderer.onTap.browseEndpoint?.browseId
                )
            } else null
        } else null

        return listOfNotNull(primary)
            .plus(
                renderer.contents
                    ?.mapNotNull { it.musicResponsiveListItemRenderer }
                    ?.mapNotNull { SearchSummaryPage.fromMusicResponsiveListItemRenderer(it, defaultArtist = shelfArtist) }
                    .orEmpty()
            )
    }

    private fun MusicCarouselShelfRenderer.toSearchSummary(): SearchSummary? {
        val titleText =
            header?.musicCarouselShelfBasicHeaderRenderer?.title?.runs
                ?.joinToString(separator = "") { it.text }
                ?.trim()
                ?.takeIf { it.isNotBlank() }
                ?: "Other"
        val items = contents.mapNotNull { content ->
            content.musicResponsiveListItemRenderer?.let { SearchSummaryPage.fromMusicResponsiveListItemRenderer(it) }
                ?: content.musicTwoRowItemRenderer?.let { SearchSummaryPage.fromMusicTwoRowItemRenderer(it) }
        }.distinctBy { it.id }
        if (items.isEmpty()) return null
        return SearchSummary(title = titleText, items = items)
    }

    private fun GridRenderer.toSearchSummary(): SearchSummary? {
        val titleText =
            header?.gridHeaderRenderer?.title?.runs
                ?.joinToString(separator = "") { it.text }
                ?.trim()
                ?.takeIf { it.isNotBlank() }
                ?: "Other"
        val items = items.mapNotNull { item ->
            item.musicTwoRowItemRenderer?.let { SearchSummaryPage.fromMusicTwoRowItemRenderer(it) }
        }.distinctBy { it.id }
        if (items.isEmpty()) return null
        return SearchSummary(title = titleText, items = items)
    }

    private suspend fun searchSummaryInternal(
        query: String,
        requestLocale: YouTubeLocale,
        accountKey: String?,
        allowCorrectionRetry: Boolean = true,
    ): SearchSummaryPage {
        val response = searchClient(accountKey).search(
            WEB_REMIX,
            query,
            requestLocale = requestLocale,
            forceAnonymous = accountKey == null,
            glOverride = searchGl(requestLocale),
        )
            .body<SearchResponse>()
        val contents = response.sections()
        var featuredSongId: String? = null
        val summaries = mutableListOf<SearchSummary>()
        val correctedQuery = extractCorrectedQuery(contents)

        fun addCard(card: MusicCardShelfRenderer) {
            val primary = SearchSummaryPage.fromMusicCardShelfRenderer(card)
            val items = parseCardShelfItems(card, primary)
            if (featuredSongId == null && primary is SongItem) featuredSongId = primary.id
            if (items.isNotEmpty()) summaries += SearchSummary("Top results", items)
        }

        contents.forEach { content ->
            content.musicCardShelfRenderer?.let(::addCard)
            content.itemSectionRenderer?.contents?.forEach { item ->
                item.musicCardShelfRenderer?.let(::addCard)
                item.musicResponsiveListItemRenderer
                    ?.let { SearchSummaryPage.fromMusicResponsiveListItemRenderer(it) }
                    ?.let { summaries += SearchSummary("Top results", listOf(it)) }
                item.musicShelfRenderer?.toSearchSummary()?.let(summaries::add)
                item.gridRenderer?.toSearchSummary()?.let(summaries::add)
            }
            content.musicShelfRenderer?.toSearchSummary()?.let(summaries::add)
            content.musicCarouselShelfRenderer?.toSearchSummary()?.let(summaries::add)
            content.gridRenderer?.toSearchSummary()?.let(summaries::add)
        }

        val page = SearchSummaryPage(summaries, correctedQuery, featuredSongId)

        if (allowCorrectionRetry &&
            page.summaries.all { it.items.isEmpty() } &&
            !correctedQuery.isNullOrBlank() &&
            !correctedQuery.equals(query.trim(), ignoreCase = true)
        ) {
            return searchSummaryInternal(
                query = correctedQuery,
                requestLocale = requestLocale,
                accountKey = accountKey,
                allowCorrectionRetry = false,
            ).copy(correctedQuery = correctedQuery)
        }

        return page
    }

    private suspend fun searchInternal(
        query: String,
        params: String,
        requestLocale: YouTubeLocale,
        accountKey: String? = null,
        allowCorrectionRetry: Boolean = true,
    ): SearchResult {
        val contents = searchClient(accountKey).search(
            WEB_REMIX,
            query,
            params,
            requestLocale = requestLocale,
            forceAnonymous = accountKey == null,
            glOverride = searchGl(requestLocale),
        )
            .body<SearchResponse>().sections()
        val correctedQuery = extractCorrectedQuery(contents)
        val shelves =
            contents.flatMap { content ->
                buildList {
                    content.musicShelfRenderer?.let { add(it) }
                    content.itemSectionRenderer?.contents
                        ?.mapNotNull { it.musicShelfRenderer }
                        ?.let { addAll(it) }
                }
            }
        val inlineItems =
            contents.flatMap { content ->
                buildList {
                    content.musicCardShelfRenderer?.let { addAll(parseCardShelfItems(it)) }
                    content.musicCarouselShelfRenderer?.contents?.forEach { c ->
                        c.musicResponsiveListItemRenderer?.let { SearchPage.toYTItem(it) }?.let(::add)
                        c.musicTwoRowItemRenderer?.let { SearchSummaryPage.fromMusicTwoRowItemRenderer(it) }?.let(::add)
                    }
                    content.gridRenderer?.items?.forEach { item ->
                        item.musicTwoRowItemRenderer?.let { SearchSummaryPage.fromMusicTwoRowItemRenderer(it) }?.let(::add)
                    }
                    content.itemSectionRenderer?.contents?.forEach { item ->
                        item.musicResponsiveListItemRenderer?.let { SearchPage.toYTItem(it) }?.let(::add)
                        item.musicCardShelfRenderer?.let { addAll(parseCardShelfItems(it)) }
                        item.gridRenderer?.items?.forEach { gridItem ->
                            gridItem.musicTwoRowItemRenderer?.let { SearchSummaryPage.fromMusicTwoRowItemRenderer(it) }?.let(::add)
                        }
                    }
                }
            }
        val items = shelves
            .flatMap { it.contents?.getItems().orEmpty() }
            .mapNotNull { SearchPage.toYTItem(it) }
            .plus(inlineItems)
            .distinctBy { it.id }

        if (allowCorrectionRetry &&
            items.isEmpty() &&
            !correctedQuery.isNullOrBlank() &&
            !correctedQuery.equals(query.trim(), ignoreCase = true)
        ) {
            return searchInternal(
                query = correctedQuery,
                params = params,
                requestLocale = requestLocale,
                accountKey = accountKey,
                allowCorrectionRetry = false,
            )
        }

        return SearchResult(
            items = items,
            continuation =
                shelves
                    .asSequence()
                    .mapNotNull { it.continuations?.getContinuation() ?: it.contents?.getContinuation() }
                    .firstOrNull()
        ).also { page -> page.continuation?.let { rememberContinuation(searchContinuationKey(accountKey, it), requestLocale) } }
    }

    suspend fun searchContinuation(continuation: String, accountKey: String? = null): Result<SearchResult> = runCatching {
        val requestLocale = continuationLocales[searchContinuationKey(accountKey, continuation)] ?: locale
        val response = searchClient(accountKey).search(
            WEB_REMIX,
            continuation = continuation,
            requestLocale = requestLocale,
            forceAnonymous = accountKey == null,
            glOverride = searchGl(requestLocale),
        )
            .body<SearchResponse>()
        val continuationPage = response.continuationContents?.musicShelfContinuation
        val appended = (response.onResponseReceivedActions.orEmpty() + response.onResponseReceivedCommands.orEmpty())
            .flatMap { it.appendContinuationItemsAction?.continuationItems.orEmpty() }
        val shelves = response.sections().mapNotNull { it.musicShelfRenderer }
        val renderers = continuationPage?.contents.orEmpty().mapNotNull { it.musicResponsiveListItemRenderer } +
            appended.getItems() + shelves.flatMap { it.contents?.getItems().orEmpty() }
        SearchResult(
            items = renderers.mapNotNull { SearchPage.toYTItem(it) }.distinctBy { it::class to it.id },
            continuation = continuationPage?.continuations?.getContinuation()
                ?: continuationPage?.contents?.firstNotNullOfOrNull {
                    it.continuationItemRenderer?.continuationEndpoint?.continuationCommand?.token
                }
                ?: appended.getContinuation()
                ?: shelves.firstNotNullOfOrNull { it.continuations?.getContinuation() ?: it.contents?.getContinuation() }
        ).also { page -> page.continuation?.let { rememberContinuation(searchContinuationKey(accountKey, it), requestLocale) } }
    }

    private fun MusicShelfRenderer.toSearchSummary(): SearchSummary? {
        val titleText =
            title
                ?.runs
                ?.joinToString(separator = "") { it.text }
                ?.takeIf { it.isNotBlank() }
                ?: "Other"

        val lowerTitle = titleText.lowercase()
        val isVideoShelf = lowerTitle.contains("video") ||
            lowerTitle.contains("vídeo") ||
            lowerTitle.contains("vidéo") ||
            lowerTitle.contains("видео") ||
            lowerTitle.contains("동영상") ||
            lowerTitle.contains("视频") ||
            lowerTitle.contains("動画") ||
            bottomEndpoint?.searchEndpoint?.params?.contains("QIQAW") == true ||
            bottomEndpoint?.searchEndpoint?.params == SearchFilter.FILTER_VIDEO.value

        val items =
            contents
                ?.getItems()
                ?.mapNotNull { SearchSummaryPage.fromMusicResponsiveListItemRenderer(it) }
                ?.map { item ->
                    if (isVideoShelf && item is SongItem && !item.isVideo) {
                        item.copy(isVideo = true)
                    } else {
                        item
                    }
                }
                ?.distinctBy { it.id }
                .orEmpty()
        if (items.isEmpty()) return null

        return SearchSummary(title = titleText, items = items)
    }

    suspend fun album(
        browseId: String,
        withSongs: Boolean = true,
        requireComplete: Boolean = false,
        listing: AlbumItem? = null,
    ): Result<AlbumPage> = runCatching {
        val response = innerTube.browse(WEB_REMIX, browseId, setLogin = requireComplete && hasLoginCookie()).body<BrowseResponse>()
        val playlistId = (AlbumPage.getPlaylistId(response) ?: listing?.playlistId)?.removePrefix("VL")
            ?: throw IllegalStateException("Missing album playlist id for $browseId")
        val albumTitle = AlbumPage.getTitle(response) ?: listing?.title
            ?: throw IllegalStateException("Missing album title for $browseId")
        val albumArtists = AlbumPage.getArtists(response).takeIf { it.isNotEmpty() } ?: listing?.artists
        val albumYear = AlbumPage.getYear(response) ?: listing?.year
        val albumThumbnail = AlbumPage.getThumbnail(response) ?: listing?.thumbnail?.takeIf { it.isNotBlank() }
            ?: throw IllegalStateException("Missing album thumbnail url for $browseId")
        val albumItem = AlbumItem(
            browseId = browseId,
            playlistId = playlistId,
            title = albumTitle,
            artists = albumArtists,
            year = albumYear,
            thumbnail = albumThumbnail,
            explicit = false, // TODO: Extract explicit badge for albums from YouTube response
        )
        val inlineSongs = if (withSongs) AlbumPage.getSongs(response, albumItem) else emptyList()
        val hasCompleteInlineTracks = inlineSongs.isNotEmpty() &&
            inlineSongs.size == AlbumPage.getSongRenderers(response).size && AlbumPage.getSongContinuation(response) == null
        val songs = if (requireComplete && hasCompleteInlineTracks) {
            inlineSongs
        } else if (withSongs) {
            val fetchedSongs = runCatching {
                albumSongs(playlistId, albumItem, requireComplete).getOrThrow()
            }.getOrElse { error ->
                if (error is CancellationException || requireComplete) throw error
                if (inlineSongs.isNotEmpty()) {
                    inlineSongs
                } else {
                    throw error
                }
            }

            if (fetchedSongs.isEmpty() && inlineSongs.isNotEmpty()) {
                inlineSongs
            } else {
                fetchedSongs
            }
        } else {
            emptyList()
        }

        AlbumPage(
            album = albumItem,
            songs = songs,
            otherVersions = response.contents?.twoColumnBrowseResultsRenderer?.secondaryContents?.sectionListRenderer?.contents
                ?.mapNotNull { it.musicCarouselShelfRenderer }
                ?.flatMap { it.contents }
                ?.mapNotNull { it.musicTwoRowItemRenderer }
                ?.mapNotNull(NewReleaseAlbumPage::fromMusicTwoRowItemRenderer)
                ?.distinctBy { it.id }
                .orEmpty()
        )
    }

    suspend fun albumSongs(playlistId: String, album: AlbumItem? = null, requireComplete: Boolean = false): Result<List<SongItem>> = runCatching {
        val setLogin = requireComplete && hasLoginCookie()
        var response = innerTube.browse(WEB_REMIX, "VL$playlistId", setLogin = setLogin).body<BrowseResponse>()
        val songs = linkedMapOf<String, SongItem>()

        fun appendSongs(
            candidates: List<MusicResponsiveListItemRenderer>,
            parsedSongs: List<SongItem>,
            source: String,
        ): Boolean {
            if (candidates.isNotEmpty() && parsedSongs.isEmpty()) {
                throw IllegalStateException("Unable to parse album songs from $source for playlist $playlistId")
            }

            val previousSize = songs.size
            parsedSongs.forEach { songs.putIfAbsent(it.id, it) }
            return songs.size > previousSize
        }

        appendSongs(
            candidates = AlbumPage.getSongRenderers(response),
            parsedSongs = AlbumPage.getSongs(response, album),
            source = "initial response",
        )

        var continuation = AlbumPage.getSongContinuation(response)
        val seenContinuations = mutableSetOf<String>()
        var requestCount = 0
        val maxRequests = 50 // Prevent excessive API calls

        var consecutiveEmptyResponses = 0
        while (continuation != null && requestCount < maxRequests) {
            if (continuation in seenContinuations) {
                break
            }
            seenContinuations.add(continuation)
            requestCount++
            
            response = innerTube.browse(
                client = WEB_REMIX,
                continuation = continuation,
                setLogin = setLogin,
            ).body<BrowseResponse>()

            val newSongCandidates = AlbumPage.getContinuationSongRenderers(response)
            val newSongs = AlbumPage.getContinuationSongs(response, album)
            val hasNewSongs = if (newSongCandidates.isNotEmpty() || newSongs.isNotEmpty()) {
                appendSongs(
                    candidates = newSongCandidates,
                    parsedSongs = newSongs,
                    source = "continuation response",
                )
            } else {
                false
            }

            if (!hasNewSongs) {
                consecutiveEmptyResponses++
                if (consecutiveEmptyResponses >= 2) break
            } else {
                consecutiveEmptyResponses = 0
            }

            continuation = AlbumPage.getNextSongContinuation(response)
        }
        check(!requireComplete || continuation == null) { "Could not load all tracks for album playlist $playlistId" }
        songs.values.toList()
    }

    suspend fun artist(browseId: String): Result<ArtistPage> = runCatching {
        val response = innerTube.browse(WEB_REMIX, browseId).body<BrowseResponse>()
        val immersiveHeader = response.header?.musicImmersiveHeaderRenderer
        val subscribeButtonRenderer = immersiveHeader?.subscriptionButton?.subscribeButtonRenderer

        ArtistPage(
            artist = ArtistItem(
                id = browseId,
                title = immersiveHeader?.title?.runs?.firstOrNull()?.text
                    ?: response.header?.musicVisualHeaderRenderer?.title?.runs?.firstOrNull()?.text
                    ?: response.header?.musicHeaderRenderer?.title?.runs?.firstOrNull()?.text!!,
                thumbnail = immersiveHeader?.thumbnail?.musicThumbnailRenderer?.getThumbnailUrl()
                    ?: response.header?.musicVisualHeaderRenderer?.foregroundThumbnail?.musicThumbnailRenderer?.getThumbnailUrl()
                    ?: response.header?.musicDetailHeaderRenderer?.thumbnail?.musicThumbnailRenderer?.getThumbnailUrl(),
                channelId = subscribeButtonRenderer?.channelId,
                playEndpoint = response.contents?.singleColumnBrowseResultsRenderer?.tabs?.firstOrNull()
                    ?.tabRenderer?.content?.sectionListRenderer?.contents?.firstOrNull()?.musicShelfRenderer
                    ?.contents?.firstOrNull()?.musicResponsiveListItemRenderer?.overlay?.musicItemThumbnailOverlayRenderer
                    ?.content?.musicPlayButtonRenderer?.playNavigationEndpoint?.watchEndpoint,
                shuffleEndpoint = immersiveHeader?.playButton?.buttonRenderer?.navigationEndpoint?.watchEndpoint
                    ?: response.contents?.singleColumnBrowseResultsRenderer?.tabs?.firstOrNull()?.tabRenderer?.content?.sectionListRenderer
                        ?.contents?.firstOrNull()?.musicShelfRenderer?.contents?.firstOrNull()?.musicResponsiveListItemRenderer?.navigationEndpoint?.watchPlaylistEndpoint,
                radioEndpoint = immersiveHeader?.startRadioButton?.buttonRenderer?.navigationEndpoint?.watchEndpoint,
                subscriberCountText = subscribeButtonRenderer?.subscriberCountText?.runs?.firstOrNull()?.text
                    ?: subscribeButtonRenderer?.subscriberCountWithSubscribeText?.runs?.firstOrNull()?.text,
                monthlyListenerCountText = immersiveHeader?.monthlyListenerCount?.runs?.firstOrNull()?.text,
            ),
            sections = response.contents?.singleColumnBrowseResultsRenderer?.tabs?.firstOrNull()
                ?.tabRenderer?.content?.sectionListRenderer?.contents
                ?.mapNotNull(ArtistPage::fromSectionListRendererContent)!!,
            description = immersiveHeader?.description?.runs?.firstOrNull()?.text
        )
    }

    suspend fun artistItems(endpoint: BrowseEndpoint): Result<ArtistItemsPage> = runCatching {
        val response = innerTube.browse(WEB_REMIX, endpoint.browseId, endpoint.params).body<BrowseResponse>()
        val sectionContents = response.artistItemsSectionContents()
        val gridRenderer = sectionContents.firstNotNullOfOrNull { it.findGridRenderer() }
        if (gridRenderer != null) {
            ArtistItemsPage(
                title = gridRenderer.header?.gridHeaderRenderer?.title?.runs?.firstOrNull()?.text.orEmpty(),
                items = gridRenderer.items.mapNotNull {
                    it.musicTwoRowItemRenderer?.let { renderer ->
                        ArtistItemsPage.fromMusicTwoRowItemRenderer(renderer)
                    }
                },
                continuation = gridRenderer.continuations?.getContinuation()
            )
        } else {
            val musicPlaylistShelfRenderer = sectionContents.firstNotNullOfOrNull { it.findMusicPlaylistShelfRenderer() }
            val musicShelfRenderer = sectionContents.firstNotNullOfOrNull { it.findMusicShelfRenderer() }
            val shelfContents = musicPlaylistShelfRenderer?.contents ?: musicShelfRenderer?.contents.orEmpty()
            ArtistItemsPage(
                title = response.header?.musicHeaderRenderer?.title?.runs?.firstOrNull()?.text
                    ?: musicShelfRenderer?.title?.runs?.firstOrNull()?.text
                    ?: "",
                items = shelfContents.getItems().mapNotNull {
                        ArtistItemsPage.fromMusicResponsiveListItemRenderer(it)
                    },
                continuation = shelfContents.getContinuation()
                    ?: musicPlaylistShelfRenderer?.continuations?.getContinuation()
                    ?: musicShelfRenderer?.continuations?.getContinuation()
            )
        }
    }

    private fun BrowseResponse.artistItemsSectionContents(): List<SectionListRenderer.Content> =
        contents?.singleColumnBrowseResultsRenderer?.tabs?.firstOrNull()
            ?.tabRenderer?.content?.sectionListRenderer?.contents.orEmpty()

    private fun SectionListRenderer.Content.findGridRenderer(): GridRenderer? =
        gridRenderer ?: itemSectionRenderer?.contents?.firstNotNullOfOrNull { it.gridRenderer }

    private fun SectionListRenderer.Content.findMusicPlaylistShelfRenderer(): MusicPlaylistShelfRenderer? =
        musicPlaylistShelfRenderer

    private fun SectionListRenderer.Content.findMusicShelfRenderer(): MusicShelfRenderer? =
        musicShelfRenderer ?: itemSectionRenderer?.contents?.firstNotNullOfOrNull { it.musicShelfRenderer }

    suspend fun artistItemsContinuation(continuation: String): Result<ArtistItemsContinuationPage> = runCatching {
        val response = innerTube.browse(WEB_REMIX, continuation = continuation).body<BrowseResponse>()

        when {
            response.continuationContents?.gridContinuation != null -> {
                val gridContinuation = response.continuationContents.gridContinuation
                val items = gridContinuation.items.mapNotNull {
                    it.musicTwoRowItemRenderer?.let { renderer ->
                        ArtistItemsPage.fromMusicTwoRowItemRenderer(renderer)
                    }
                }
                ArtistItemsContinuationPage(
                    items = items,
                    continuation = if (items.isEmpty()) null else gridContinuation.continuations?.getContinuation()
                )
            }

            response.continuationContents?.musicPlaylistShelfContinuation != null -> {
                val musicPlaylistShelfContinuation = response.continuationContents.musicPlaylistShelfContinuation
                val items = musicPlaylistShelfContinuation.contents.getItems().mapNotNull {
                    ArtistItemsPage.fromMusicResponsiveListItemRenderer(it)
                }
                ArtistItemsContinuationPage(
                    items = items,
                    continuation = if (items.isEmpty()) null else musicPlaylistShelfContinuation.continuations?.getContinuation()
                )
            }

            else -> {
                val continuationItems = response.onResponseReceivedActions?.firstOrNull()
                    ?.appendContinuationItemsAction?.continuationItems
                val items = continuationItems?.getItems()?.mapNotNull {
                    ArtistItemsPage.fromMusicResponsiveListItemRenderer(it)
                } ?: emptyList()
                ArtistItemsContinuationPage(
                    items = items,
                    continuation = if (items.isEmpty()) null else continuationItems?.getContinuation()
                )
            }
        }
    }

    suspend fun playlist(playlistId: String): Result<PlaylistPage> = playlist(playlistId, locale)

    private suspend fun playlist(playlistId: String, requestLocale: YouTubeLocale): Result<PlaylistPage> = runCatching {
        val browseId = if (playlistId.startsWith("VL")) playlistId else "VL$playlistId"
        val response = innerTube.browse(
            client = WEB_REMIX,
            browseId = browseId,
            setLogin = true,
            requestLocale = requestLocale
        ).body<BrowseResponse>()
        val base = response.contents?.twoColumnBrowseResultsRenderer?.tabs?.firstOrNull()?.tabRenderer?.content?.sectionListRenderer?.contents?.firstOrNull()
        val header = base?.musicResponsiveHeaderRenderer ?: base?.musicEditablePlaylistDetailHeaderRenderer?.header?.musicResponsiveHeaderRenderer

        // Fallback for special playlists like "Liked Music" (ID: "LM") that use
        // a musicDetailHeaderRenderer at the top-level response header instead of
        // the twoColumnBrowseResultsRenderer layout. Without this, syncing these
        // playlists always fails with "Failed to sync playlist from YouTube".
        if (header == null) {
            val detailHeader = response.header?.musicDetailHeaderRenderer
                ?: response.header?.musicEditablePlaylistDetailHeaderRenderer?.header?.musicDetailHeaderRenderer
                ?: throw IllegalStateException("PLAYLIST_PRIVATE")

            val title = detailHeader.title.runs?.firstOrNull()?.text
                ?: throw IllegalStateException("PLAYLIST_PRIVATE")
            val thumbnail = detailHeader.thumbnail.getThumbnailUrl() ?: ""

            // Songs live in singleColumnBrowseResultsRenderer for this layout
            val singleColContents = response.contents?.singleColumnBrowseResultsRenderer?.tabs
                ?.firstOrNull()?.tabRenderer?.content?.sectionListRenderer?.contents
            val shelfContents = singleColContents
                ?.firstNotNullOfOrNull { it.musicPlaylistShelfRenderer?.contents }
                ?: singleColContents?.firstNotNullOfOrNull { it.musicShelfRenderer?.contents }
                ?: emptyList()

            val songs = shelfContents
                .mapNotNull { it.musicResponsiveListItemRenderer }
                .mapNotNull { PlaylistPage.fromMusicResponsiveListItemRenderer(it) }

            val continuation = singleColContents
                ?.firstNotNullOfOrNull { it.musicPlaylistShelfRenderer?.continuations?.getContinuation() }
                ?: singleColContents?.firstNotNullOfOrNull { it.musicShelfRenderer?.continuations?.getContinuation() }

            return@runCatching PlaylistPage(
                playlist = PlaylistItem(
                    id = playlistId,
                    title = title,
                    author = null,
                    songCountText = PageHelper.extractPlaylistSongCountText(detailHeader.secondSubtitle.runs)
                        ?: detailHeader.secondSubtitle.runs?.firstOrNull()?.text,
                    thumbnail = thumbnail,
                    description = detailHeader.description?.runs?.joinToString("") { it.text },
                    playEndpoint = null,
                    shuffleEndpoint = null,
                    radioEndpoint = null,
                    isEditable = false
                ),
                songs = songs,
                songsContinuation = null,
                continuation = continuation
            )
        }

        val title = header.title.runs?.firstOrNull()?.text ?: throw IllegalStateException("PLAYLIST_PRIVATE")
        val thumbnail = header.thumbnail?.getThumbnailUrl()
            ?: base?.musicEditablePlaylistDetailHeaderRenderer?.header?.musicDetailHeaderRenderer?.thumbnail?.getThumbnailUrl()
            ?: ""

        val editable = base?.musicEditablePlaylistDetailHeaderRenderer != null

        val headerMenuItems =
            header.buttons.firstOrNull { it.menuRenderer != null }?.menuRenderer?.items.orEmpty()

        val allFirstColumnContents = response.contents?.twoColumnBrowseResultsRenderer?.tabs
            ?.firstOrNull()?.tabRenderer?.content?.sectionListRenderer?.contents.orEmpty()
        val description = base?.musicEditablePlaylistDetailHeaderRenderer?.header
            ?.musicDetailHeaderRenderer?.description?.runs?.joinToString("") { it.text }
            ?: allFirstColumnContents.firstNotNullOfOrNull {
                it.musicDescriptionShelfRenderer?.description?.runs?.joinToString("") { run -> run.text }
            }

        PlaylistPage(
            playlist = PlaylistItem(
                id = playlistId,
                title = title,
                author = header.straplineTextOne?.runs?.firstOrNull()?.let {
                    Artist(
                        name = it.text,
                        id = it.navigationEndpoint?.browseEndpoint?.browseId
                    )
                },
                songCountText = PageHelper.extractPlaylistSongCountText(header.secondSubtitle?.runs)
                    ?: header.secondSubtitle?.runs?.firstOrNull()?.text,
                thumbnail = thumbnail,
                description = description,
                playEndpoint = header.buttons.firstOrNull()?.musicPlayButtonRenderer?.playNavigationEndpoint?.anyWatchEndpoint,
                shuffleEndpoint = headerMenuItems.firstOrNull()?.menuNavigationItemRenderer?.navigationEndpoint?.watchPlaylistEndpoint,
                radioEndpoint = headerMenuItems.find {
                    it.menuNavigationItemRenderer?.icon?.iconType == "MIX"
                }?.menuNavigationItemRenderer?.navigationEndpoint?.watchPlaylistEndpoint,
                isEditable = editable
            ),
            songs = response.contents?.twoColumnBrowseResultsRenderer?.secondaryContents?.sectionListRenderer
                ?.contents?.firstOrNull()?.musicPlaylistShelfRenderer?.contents?.getItems()?.mapNotNull {
                    PlaylistPage.fromMusicResponsiveListItemRenderer(it)
                } ?: emptyList(),
            songsContinuation = response.contents?.twoColumnBrowseResultsRenderer?.secondaryContents?.sectionListRenderer
                ?.contents?.firstOrNull()?.musicPlaylistShelfRenderer?.let { shelf ->
                    shelf.contents.getContinuation() ?: shelf.continuations?.getContinuation()
                },
            continuation = response.contents?.twoColumnBrowseResultsRenderer?.secondaryContents?.sectionListRenderer
                ?.continuations?.getContinuation()
        )
    }

    suspend fun playlistContinuation(continuation: String): Result<PlaylistContinuationPage> = runCatching {
        val response = innerTube.browse(
            client = WEB_REMIX,
            continuation = continuation,
            browseId = "",
            setLogin = true
        ).body<BrowseResponse>()

        playlistContinuationPageFromResponse(response)
    }

    @Volatile
    private var inMemoryCachedHome: HomePage? = null
    @Volatile
    private var inMemoryCachedHomeTimestamp: Long = 0L
    @Volatile
    private var inMemoryCachedHomeKey: String? = null
    private val homeFetchMutex = Mutex()

    fun invalidateHomeCache() {
        inMemoryCachedHome = null
        inMemoryCachedHomeTimestamp = 0L
        inMemoryCachedHomeKey = null
    }

    /**
     * Identity of the request context a cached home belongs to. BUGFIX: the cache used to be
     * shared regardless of auth, so a home fetched (by Quick Picks / Feed) before the signed-in
     * cookie reached the client was served to Explore as the "personalised" home — Explore showed
     * generic/anonymous shelves until a pull-to-refresh invalidated the cache.
     */
    private fun homeCacheKey(): String {
        val state = authState
        return listOf(
            state.cookie?.hashCode()?.toString().orEmpty(),
            state.dataSyncId.orEmpty(),
            innerTube.useLoginForBrowse.toString(),
            personalizedExploreEnabled.toString(),
            innerTube.locale.gl,
            innerTube.locale.hl,
        ).joinToString("|")
    }

    private fun cachedHomeFor(key: String): HomePage? {
        val cached = inMemoryCachedHome ?: return null
        if (inMemoryCachedHomeKey != key) return null
        if (System.currentTimeMillis() - inMemoryCachedHomeTimestamp >= 60_000L) return null
        return cached
    }

    suspend fun home(continuation: String? = null, params: String? = null, forceRefresh: Boolean = false): Result<HomePage> = runCatching {
        if (continuation != null) {
            return@runCatching homeContinuation(continuation).getOrThrow()
        }

        // Cache and deduplicate default home feed (continuation == null && params == null)
        if (params == null) {
            if (!forceRefresh) {
                cachedHomeFor(homeCacheKey())?.let { return@runCatching it }
            }

            homeFetchMutex.withLock {
                // Snapshot the context BEFORE fetching so a response is only ever cached under the
                // auth/locale it was actually requested with.
                val requestKey = homeCacheKey()
                if (!forceRefresh) {
                    cachedHomeFor(requestKey)?.let { return@runCatching it }
                }
                val fresh = fetchHomeInternal(null).getOrThrow()
                if (fresh.sections.isNotEmpty() && homeCacheKey() == requestKey) {
                    inMemoryCachedHome = fresh
                    inMemoryCachedHomeTimestamp = System.currentTimeMillis()
                    inMemoryCachedHomeKey = requestKey
                }
                fresh
            }
        } else {
            fetchHomeInternal(params).getOrThrow()
        }
    }

    private suspend fun fetchHomeInternal(params: String?): Result<HomePage> =
        withLocaleFallback({ it.sections.isEmpty() }) { requestLocale -> fetchHome(params, requestLocale) }

    private suspend fun fetchHome(params: String?, requestLocale: YouTubeLocale): HomePage {
        val hasAuth = hasLoginCookie()
        val forceAnon = !hasAuth && !personalizedExploreEnabled
        val setLogin = hasAuth || !forceAnon
        val response = innerTube.browse(
            WEB_REMIX,
            browseId = "FEmusic_home",
            params = params,
            setLogin = setLogin,
            forceAnonymous = forceAnon,
            requestLocale = requestLocale
        ).body<BrowseResponse>()
        val sectionListRender = response.contents?.singleColumnBrowseResultsRenderer?.tabs?.firstOrNull()
            ?.tabRenderer?.content?.sectionListRenderer
            ?: response.contents?.sectionListRenderer
        val continuation = sectionListRender?.continuations?.getContinuation()
            ?: response.continuationContents?.sectionListContinuation?.continuations?.getContinuation()
        val sections = (sectionListRender?.contents?.mapNotNull {
            HomePage.Section.fromSectionListContent(it)
        } ?: response.continuationContents?.sectionListContinuation?.contents?.mapNotNull {
            HomePage.Section.fromSectionListContent(it)
        }.orEmpty()).toMutableList()
        val chips = sectionListRender?.header?.chipCloudRenderer?.chips?.mapNotNull { HomePage.Chip.fromChipCloudChipRenderer(it) }

        rememberContinuation(continuation, requestLocale)
        return HomePage(chips, sections, continuation)
    }

    private suspend fun homeContinuation(continuation: String): Result<HomePage> = runCatching {
        val requestLocale = continuationLocales[continuation] ?: locale
        val hasAuth = hasLoginCookie()
        val forceAnon = !hasAuth && !personalizedExploreEnabled
        val setLogin = hasAuth || !forceAnon
        val response =
            innerTube.browse(
                WEB_REMIX,
                continuation = continuation,
                setLogin = setLogin,
                forceAnonymous = forceAnon,
                requestLocale = requestLocale
            ).body<BrowseResponse>()
        val sections = response.continuationContents?.sectionListContinuation?.contents
            ?.mapNotNull {
                HomePage.Section.fromSectionListContent(it)
            }.orEmpty()
        val nextContinuation = response.continuationContents?.sectionListContinuation
            ?.continuations?.getContinuation()
        rememberContinuation(nextContinuation, requestLocale)
        HomePage(
            chips = null,
            sections = sections,
            continuation = nextContinuation
        )
    }

    suspend fun explore(browseId: String? = null, params: String? = null): Result<ExplorePage> =
        withLocaleFallback({ it.sections.isEmpty() && it.newReleaseAlbums.isEmpty() }) { requestLocale ->
            fetchExplore(browseId, params, requestLocale)
        }

    private suspend fun fetchExplore(browseId: String?, params: String?, requestLocale: YouTubeLocale): ExplorePage {
        val targetBrowseId = browseId ?: "FEmusic_explore"
        val hasAuth = hasLoginCookie()
        val forceAnon = !hasAuth && !personalizedExploreEnabled
        val setLogin = hasAuth || !forceAnon
        val response = innerTube.browse(
            WEB_REMIX,
            browseId = targetBrowseId,
            params = params,
            setLogin = setLogin,
            forceAnonymous = forceAnon,
            requestLocale = requestLocale
        ).body<BrowseResponse>()
        val sectionListRender = response.contents?.singleColumnBrowseResultsRenderer?.tabs?.firstOrNull()
            ?.tabRenderer?.content?.sectionListRenderer
            ?: response.contents?.sectionListRenderer
        val sections = sectionListRender?.contents
            ?.mapNotNull {
                HomePage.Section.fromSectionListContent(it)
            }.orEmpty()
        val chips = sectionListRender?.header?.chipCloudRenderer?.chips?.mapNotNull { HomePage.Chip.fromChipCloudChipRenderer(it) }

        val newReleases = if (targetBrowseId == "FEmusic_explore") {
            sectionListRender?.contents?.find {
                it.musicCarouselShelfRenderer?.header?.musicCarouselShelfBasicHeaderRenderer?.moreContentButton?.buttonRenderer?.navigationEndpoint?.browseEndpoint?.browseId == "FEmusic_new_releases_albums"
            }?.musicCarouselShelfRenderer?.contents
                ?.mapNotNull { it.musicTwoRowItemRenderer }
                ?.mapNotNull(NewReleaseAlbumPage::fromMusicTwoRowItemRenderer).orEmpty()
        } else emptyList()

        return ExplorePage(
            chips = chips,
            sections = sections,
            newReleaseAlbums = newReleases
        )
    }

    suspend fun newReleaseAlbums(
        browseId: String = "FEmusic_new_releases_albums",
        params: String? = null,
    ): Result<List<AlbumItem>> = withLocaleFallback({ it.isEmpty() }) { requestLocale ->
        fetchNewReleaseAlbums(browseId, params, requestLocale)
    }

    private suspend fun fetchNewReleaseAlbums(
        browseId: String,
        params: String?,
        requestLocale: YouTubeLocale,
    ): List<AlbumItem> {
        val hasAuth = hasLoginCookie()
        val forceAnon = !hasAuth && !personalizedExploreEnabled
        val setLogin = hasAuth || !forceAnon
        val response = innerTube.browse(
            WEB_REMIX,
            browseId = browseId,
            params = params,
            setLogin = setLogin,
            forceAnonymous = forceAnon,
            requestLocale = requestLocale
        ).body<BrowseResponse>()
        val root = response.contents
        val contents = listOfNotNull(
            root?.singleColumnBrowseResultsRenderer?.tabs?.firstOrNull()?.tabRenderer?.content?.sectionListRenderer,
            root?.sectionListRenderer,
            root?.twoColumnBrowseResultsRenderer?.tabs?.firstOrNull()?.tabRenderer?.content?.sectionListRenderer,
            root?.twoColumnBrowseResultsRenderer?.secondaryContents?.sectionListRenderer,
        ).flatMap { it.contents.orEmpty() }

        return contents
            .asSequence()
            .flatMap { content ->
                when {
                    content.gridRenderer?.items != null -> {
                        content.gridRenderer.items
                            .asSequence()
                            .mapNotNull { it.musicTwoRowItemRenderer }
                            .mapNotNull(NewReleaseAlbumPage::fromMusicTwoRowItemRenderer)
                    }

                    content.musicCarouselShelfRenderer?.contents != null -> {
                        content.musicCarouselShelfRenderer.contents
                            .asSequence()
                            .mapNotNull { it.musicTwoRowItemRenderer }
                            .mapNotNull(NewReleaseAlbumPage::fromMusicTwoRowItemRenderer)
                    }

                    else -> emptySequence()
                }
            }
            .toList()
    }

    suspend fun moodAndGenres(): Result<List<unshoo.ianshulyadav.pixelmusic.innertube.models.MoodAndGenreSection>> = runCatching {
        val hasAuth = hasLoginCookie()
        val forceAnon = !hasAuth && !personalizedExploreEnabled
        val setLogin = hasAuth || !forceAnon
        val response = innerTube.browse(
            WEB_REMIX,
            browseId = "FEmusic_moods_and_genres",
            setLogin = setLogin,
            forceAnonymous = forceAnon
        ).body<BrowseResponse>()

        val contents = response.contents?.singleColumnBrowseResultsRenderer?.tabs?.firstOrNull()
            ?.tabRenderer?.content?.sectionListRenderer?.contents
            ?: response.contents?.sectionListRenderer?.contents
            .orEmpty()

        contents.mapNotNull { content ->
            val gridRenderer = content.gridRenderer ?: return@mapNotNull null
            val sectionTitle = gridRenderer.header?.gridHeaderRenderer?.title?.runs?.firstOrNull()?.text ?: return@mapNotNull null
            val items = gridRenderer.items.mapNotNull { item ->
                val navButton = item.musicNavigationButtonRenderer
                val twoRow = item.musicTwoRowItemRenderer
                when {
                    navButton != null -> {
                        val itemTitle = navButton.buttonText.runs?.firstOrNull()?.text ?: return@mapNotNull null
                        val endpoint = navButton.clickCommand.browseEndpoint
                        val stripeColor = navButton.solid?.leftStripeColor
                        unshoo.ianshulyadav.pixelmusic.innertube.models.MoodAndGenreItemData(
                            title = itemTitle,
                            stripeColor = stripeColor,
                            browseId = endpoint?.browseId ?: "FEmusic_moods_and_genres_category",
                            params = endpoint?.params,
                            thumbnailUrl = null
                        )
                    }
                    twoRow != null -> {
                        val itemTitle = twoRow.title.runs?.firstOrNull()?.text ?: return@mapNotNull null
                        val endpoint = twoRow.navigationEndpoint.browseEndpoint
                        val thumbUrl = twoRow.thumbnailRenderer.musicThumbnailRenderer?.getThumbnailUrl()
                        unshoo.ianshulyadav.pixelmusic.innertube.models.MoodAndGenreItemData(
                            title = itemTitle,
                            stripeColor = null,
                            browseId = endpoint?.browseId ?: "FEmusic_moods_and_genres_category",
                            params = endpoint?.params,
                            thumbnailUrl = thumbUrl
                        )
                    }
                    else -> null
                }
            }
            if (items.isEmpty()) null else unshoo.ianshulyadav.pixelmusic.innertube.models.MoodAndGenreSection(sectionTitle, items)
        }
    }

    suspend fun browse(browseId: String, params: String?): Result<BrowseResult> = runCatching {
        val response = innerTube.browse(WEB_REMIX, browseId = browseId, params = params).body<BrowseResponse>()
        val browseItems = response.contents?.singleColumnBrowseResultsRenderer?.tabs?.firstOrNull()?.tabRenderer?.content?.sectionListRenderer?.contents?.mapNotNull { content ->
            when {
                content.gridRenderer != null -> {
                    BrowseResult.Item(
                        title = content.gridRenderer.header?.gridHeaderRenderer?.title?.runs?.firstOrNull()?.text,
                        items = content.gridRenderer.items
                            .mapNotNull(GridRenderer.Item::musicTwoRowItemRenderer)
                            .mapNotNull(RelatedPage.Companion::fromMusicTwoRowItemRenderer)
                    )
                }

                content.musicCarouselShelfRenderer != null -> {
                    BrowseResult.Item(
                        title = content.musicCarouselShelfRenderer.header?.musicCarouselShelfBasicHeaderRenderer?.title?.runs?.firstOrNull()?.text,
                        items = content.musicCarouselShelfRenderer.contents
                            .mapNotNull(MusicCarouselShelfRenderer.Content::musicTwoRowItemRenderer)
                            .mapNotNull(RelatedPage.Companion::fromMusicTwoRowItemRenderer)
                    )
                }

                else -> null
            }
        }.orEmpty()
        val immersiveHeader = response.header?.musicImmersiveHeaderRenderer
        val headerRenderer = response.header?.musicHeaderRenderer
        val detailHeader = response.header?.musicDetailHeaderRenderer

        val headerMenuItems = headerRenderer?.buttons?.firstOrNull()?.menuRenderer?.items.orEmpty() +
            detailHeader?.menu?.menuRenderer?.items.orEmpty()

        val parsedPlayEndpoint = immersiveHeader?.playButton?.buttonRenderer?.navigationEndpoint?.watchEndpoint
            ?: headerRenderer?.buttons?.firstOrNull()?.menuRenderer?.topLevelButtons?.firstOrNull()?.buttonRenderer?.navigationEndpoint?.watchEndpoint
            ?: detailHeader?.menu?.menuRenderer?.topLevelButtons?.firstOrNull()?.buttonRenderer?.navigationEndpoint?.watchEndpoint

        val parsedShuffleEndpoint = immersiveHeader?.playButton?.buttonRenderer?.navigationEndpoint?.watchEndpoint
            ?: headerMenuItems.find {
                it.menuNavigationItemRenderer?.icon?.iconType == "MUSIC_SHUFFLE"
            }?.menuNavigationItemRenderer?.navigationEndpoint?.watchPlaylistEndpoint
            ?: headerMenuItems.find {
                it.menuNavigationItemRenderer?.icon?.iconType == "MUSIC_SHUFFLE"
            }?.menuNavigationItemRenderer?.navigationEndpoint?.watchEndpoint

        val parsedRadioEndpoint = immersiveHeader?.startRadioButton?.buttonRenderer?.navigationEndpoint?.watchEndpoint
            ?: headerMenuItems.find {
                it.menuNavigationItemRenderer?.icon?.iconType == "MIX"
            }?.menuNavigationItemRenderer?.navigationEndpoint?.watchPlaylistEndpoint
            ?: headerMenuItems.find {
                it.menuNavigationItemRenderer?.icon?.iconType == "MIX"
            }?.menuNavigationItemRenderer?.navigationEndpoint?.watchEndpoint

        val coverThumbnail = response.header?.musicImmersiveHeaderRenderer?.thumbnail?.musicThumbnailRenderer?.getThumbnailUrl()
            ?: response.header?.musicVisualHeaderRenderer?.foregroundThumbnail?.musicThumbnailRenderer?.getThumbnailUrl()
            ?: response.header?.musicDetailHeaderRenderer?.thumbnail?.musicThumbnailRenderer?.getThumbnailUrl()
            ?: response.header?.musicEditablePlaylistDetailHeaderRenderer?.header?.musicDetailHeaderRenderer?.thumbnail?.musicThumbnailRenderer?.getThumbnailUrl()
            ?: response.header?.musicEditablePlaylistDetailHeaderRenderer?.header?.musicResponsiveHeaderRenderer?.thumbnail?.musicThumbnailRenderer?.getThumbnailUrl()
            ?: response.header?.musicHeaderRenderer?.thumbnail?.thumbnails?.lastOrNull()?.normalizedUrl
            ?: response.header?.musicHeaderRenderer?.straplineThumbnail?.thumbnails?.lastOrNull()?.normalizedUrl
            ?: browseItems.asSequence()
                .filter { section ->
                    val sTitle = section.title?.lowercase() ?: ""
                    !sTitle.contains("listen again") &&
                    !sTitle.contains("recently played") &&
                    !sTitle.contains("your mix") &&
                    !sTitle.contains("mixed for you") &&
                    !sTitle.contains("favorites") &&
                    !sTitle.contains("from your history")
                }
                .flatMap { it.items.asSequence() }
                .mapNotNull { it.thumbnail }
                .firstOrNull()
            ?: browseItems.asSequence().flatMap { it.items.asSequence() }.mapNotNull { it.thumbnail }.firstOrNull()

        BrowseResult(
            title = response.header?.musicHeaderRenderer?.title?.runs?.firstOrNull()?.text
                ?: immersiveHeader?.title?.runs?.firstOrNull()?.text
                ?: detailHeader?.title?.runs?.firstOrNull()?.text,
            thumbnail = coverThumbnail,
            items = browseItems,
            playEndpoint = parsedPlayEndpoint,
            shuffleEndpoint = parsedShuffleEndpoint,
            radioEndpoint = parsedRadioEndpoint,
        )
    }

    suspend fun library(browseId: String, tabIndex: Int = 0) = runCatching {
        val response = innerTube.browse(
            client = WEB_REMIX,
            browseId = browseId,
            setLogin = true
        ).body<BrowseResponse>()

        val root = response.contents
        val sections = listOfNotNull(
            root?.singleColumnBrowseResultsRenderer?.tabs?.getOrNull(tabIndex)?.tabRenderer?.content?.sectionListRenderer,
            root?.sectionListRenderer,
            root?.twoColumnBrowseResultsRenderer?.tabs?.getOrNull(tabIndex)?.tabRenderer?.content?.sectionListRenderer,
            root?.twoColumnBrowseResultsRenderer?.secondaryContents?.sectionListRenderer,
        )
        LibraryPage.fromSections(
            sections.flatMap { it.contents.orEmpty() },
            sections.firstNotNullOfOrNull { it.continuations?.getContinuation() },
        )
    }

    suspend fun libraryContinuation(continuation: String) = runCatching {
        val response = innerTube.browse(
            client = WEB_REMIX,
            continuation = continuation,
            setLogin = true
        ).body<BrowseResponse>()

        val contents = response.continuationContents

        when {
            contents?.gridContinuation != null -> {
                val items = contents.gridContinuation.items
                    .mapNotNull(GridRenderer.Item::musicTwoRowItemRenderer)
                    .mapNotNull { LibraryPage.fromMusicTwoRowItemRenderer(it) }
                LibraryContinuationPage(
                    items = items,
                    continuation = contents.gridContinuation.continuations?.getContinuation()
                )
            }

            contents?.musicShelfContinuation?.contents != null -> {
                val items = contents.musicShelfContinuation.contents
                    .mapNotNull(MusicShelfRenderer.Content::musicResponsiveListItemRenderer)
                    .mapNotNull { LibraryPage.fromMusicResponsiveListItemRenderer(it) }
                LibraryContinuationPage(
                    items = items,
                    continuation = contents.musicShelfContinuation.continuations?.getContinuation()
                        ?: contents.musicShelfContinuation.contents.getContinuation()
                )
            }

            contents?.sectionListContinuation != null -> {
                val section = contents.sectionListContinuation
                val page = LibraryPage.fromSections(section.contents, section.continuations?.getContinuation())
                LibraryContinuationPage(page.items, page.continuation, page.recognized)
            }

            else -> {
                LibraryContinuationPage(
                    items = emptyList(),
                    continuation = null,
                    recognized = false
                )
            }
        }
    }

    suspend fun libraryRecentActivity(): Result<LibraryPage> = runCatching {
        val continuation = LibraryFilter.FILTER_RECENT_ACTIVITY.value

        val response = innerTube.browse(
            client = WEB_REMIX,
            continuation = continuation,
            setLogin = true
        ).body<BrowseResponse>()

        val gridItems = response.continuationContents?.sectionListContinuation?.contents?.firstOrNull()
            ?.gridRenderer?.items
        
        if (gridItems == null) {
            return@runCatching LibraryPage(
                items = emptyList(),
                continuation = null
            )
        }
        
        val items = gridItems.mapNotNull {
            it.musicTwoRowItemRenderer?.let { renderer ->
                LibraryPage.fromMusicTwoRowItemRenderer(renderer)
            }
        }.toMutableList()

        /*
         * We need to fetch the artist page when accessing the library because it allows to have
         * a proper playEndpoint, which is needed to correctly report the playing indicator in
         * the home page.
         *
         * Despite this, we need to use the old thumbnail because it's the proper format for a
         * square picture, which is what we need.
         */
        items.forEachIndexed { index, item ->
            if (item is ArtistItem) {
                artist(item.id).getOrNull()?.artist?.let { fetchedArtist ->
                    items[index] = fetchedArtist.copy(thumbnail = item.thumbnail)
                }
            }
        }

        LibraryPage(
            items = items,
            continuation = null
        )
    }

    suspend fun getChartsPage(countryCode: String? = null, continuation: String? = null): Result<ChartsPage> = runCatching {
        val effectiveRegion = countryCode?.takeIf { it.isNotBlank() } ?: "ZZ"
        val effectiveGl = countryCode?.takeIf { it.isNotBlank() } ?: "US"
        val requestLocale = locale.copy(gl = effectiveGl)
        try {
            val chartFormData = unshoo.ianshulyadav.pixelmusic.innertube.models.body.BrowseBody.FormData(
                selectedValues = listOf(effectiveRegion)
            )
            var response = innerTube.browse(
                client = WEB_REMIX,
                browseId = "FEmusic_charts",
                params = null,
                continuation = continuation,
                formData = chartFormData,
                forceAnonymous = true,
                requestLocale = requestLocale
            ).body<BrowseResponse>()

            var sections = parseChartsSections(response).toMutableList()
            if (sections.isEmpty() && continuation == null) {
                response = innerTube.browse(
                    client = WEB_REMIX,
                    browseId = "FEmusic_charts",
                    params = "ggMGCgQIgAQ=",
                    continuation = null,
                    formData = chartFormData,
                    forceAnonymous = true,
                    requestLocale = requestLocale
                ).body<BrowseResponse>()
                sections = parseChartsSections(response).toMutableList()
            }

            // YouTube Music FEmusic_charts often groups Top 100 / Daily Top songs inside a chart playlist shelf
            // rather than returning inline SongItems. Hydrate the primary chart playlist so Top Songs always appear!
            val hasSongSection = sections.any { sec -> sec.items.any { it is SongItem } }
            if (!hasSongSection && continuation == null) {
                val allPlaylists = sections.flatMap { it.items }.filterIsInstance<PlaylistItem>()
                val primaryChartPlaylist = allPlaylists.firstOrNull {
                    it.title.contains("Top 100", ignoreCase = true) && !it.title.contains("Video", ignoreCase = true)
                } ?: allPlaylists.firstOrNull {
                    it.title.contains("Top", ignoreCase = true) || it.title.contains("Trending", ignoreCase = true)
                } ?: allPlaylists.firstOrNull()

                if (primaryChartPlaylist != null) {
                    val chartPlaylistPage = playlist(primaryChartPlaylist.id, requestLocale).getOrNull()
                    val chartSongs = chartPlaylistPage?.songs.orEmpty()
                    if (chartSongs.isNotEmpty()) {
                        sections.add(
                            0,
                            ChartsPage.ChartSection(
                                title = primaryChartPlaylist.title.ifBlank { "Top Songs" },
                                items = chartSongs.take(30),
                                chartType = ChartsPage.ChartType.TOP
                            )
                        )
                    }
                }
            }

            ChartsPage(
                sections = sections,
                continuation = response.continuationContents?.sectionListContinuation?.continuations?.getContinuation()
            )
        } catch (e: Exception) {
            android.util.Log.e("YouTube", "Error fetching charts page", e)
            throw e
        }
    }

    private fun parseChartsSections(response: BrowseResponse): List<ChartsPage.ChartSection> {
        val sections = mutableListOf<ChartsPage.ChartSection>()
        val contents = response.contents?.singleColumnBrowseResultsRenderer?.tabs?.firstOrNull()
            ?.tabRenderer?.content?.sectionListRenderer?.contents
            ?: response.contents?.twoColumnBrowseResultsRenderer?.tabs?.firstOrNull()
                ?.tabRenderer?.content?.sectionListRenderer?.contents
            .orEmpty()

        contents.forEach { content ->
            content.musicCarouselShelfRenderer?.let { renderer ->
                val title = renderer.header?.musicCarouselShelfBasicHeaderRenderer?.title?.runs?.firstOrNull()?.text
                    ?: return@forEach
                val items = renderer.contents.mapNotNull { item ->
                    when {
                        item.musicResponsiveListItemRenderer != null -> 
                            convertToChartItem(item.musicResponsiveListItemRenderer)
                        item.musicTwoRowItemRenderer != null -> 
                            convertMusicTwoRowItem(item.musicTwoRowItemRenderer)
                        else -> null
                    }
                }
                if (items.isNotEmpty()) {
                    sections.add(
                        ChartsPage.ChartSection(
                            title = title,
                            items = items,
                            chartType = determineChartType(title)
                        )
                    )
                }
            }
            content.gridRenderer?.let { renderer ->
                val title = renderer.header?.gridHeaderRenderer?.title?.runs?.firstOrNull()?.text
                    ?: return@let
                val items = renderer.items.mapNotNull { item ->
                    item.musicTwoRowItemRenderer?.let { renderer ->
                        convertMusicTwoRowItem(renderer)
                    }
                }
                if (items.isNotEmpty()) {
                    sections.add(
                        ChartsPage.ChartSection(
                            title = title,
                            items = items,
                            chartType = ChartsPage.ChartType.NEW_RELEASES
                        )
                    )
                }
            }
            content.musicShelfRenderer?.let { renderer ->
                val title = renderer.title?.runs?.firstOrNull()?.text ?: "Top Songs"
                val items = renderer.contents?.mapNotNull { item ->
                    item.musicResponsiveListItemRenderer?.let { convertToChartItem(it) }
                }.orEmpty()
                if (items.isNotEmpty()) {
                    sections.add(
                        ChartsPage.ChartSection(
                            title = title,
                            items = items,
                            chartType = ChartsPage.ChartType.TOP
                        )
                    )
                }
            }
        }
        return sections
    }

    private fun determineChartType(title: String): ChartsPage.ChartType {
        return when {
            title.contains("Trending", ignoreCase = true) -> ChartsPage.ChartType.TRENDING
            title.contains("Top", ignoreCase = true) -> ChartsPage.ChartType.TOP
            else -> ChartsPage.ChartType.GENRE
        }
    }

    private fun convertToChartItem(renderer: MusicResponsiveListItemRenderer): YTItem? {
        return try {
            val flexSize = renderer.flexColumns.size
            if (flexSize < 1) return null

            val firstColumn = renderer.flexColumns.getOrNull(0)
                ?.musicResponsiveListItemFlexColumnRenderer
                ?.text ?: return null

            val secondColumn = renderer.flexColumns.getOrNull(1)
                ?.musicResponsiveListItemFlexColumnRenderer
                ?.text

            val titleRun = firstColumn.runs?.firstOrNull() ?: return null
            val title = titleRun.text.takeIf { it.isNotBlank() } ?: return null
            val thumbnailUrl = renderer.thumbnail?.musicThumbnailRenderer?.getThumbnailUrl() ?: ""

            // Handle Top Artists shelf in FEmusic_charts (where items have a channel browseId instead of videoId)
            val browseId = renderer.navigationEndpoint?.browseEndpoint?.browseId
                ?: titleRun.navigationEndpoint?.browseEndpoint?.browseId
            if (browseId != null && (renderer.isArtist || browseId.startsWith("UC"))) {
                return ArtistItem(
                    id = browseId,
                    title = title,
                    thumbnail = thumbnailUrl,
                    shuffleEndpoint = null,
                    radioEndpoint = null
                )
            }

            // Try primary videoId, fall back to navigationEndpoint on the title run or overlay
            val videoId = renderer.playlistItemData?.videoId
                ?: renderer.navigationEndpoint?.watchEndpoint?.videoId
                ?: renderer.flexColumns.getOrNull(0)
                    ?.musicResponsiveListItemFlexColumnRenderer
                    ?.text?.runs?.firstOrNull()
                    ?.navigationEndpoint?.watchEndpoint?.videoId
                ?: renderer.overlay?.musicItemThumbnailOverlayRenderer
                    ?.content?.musicPlayButtonRenderer
                    ?.playNavigationEndpoint?.watchEndpoint?.videoId
            if (videoId.isNullOrBlank()) return null

            val artists = secondColumn?.runs?.mapNotNull { run ->
                run.text.takeIf { it.isNotBlank() }?.let { name ->
                    Artist(
                        name = name,
                        id = run.navigationEndpoint?.browseEndpoint?.browseId
                    )
                }
            } ?: emptyList()

            val thirdColumn = if (flexSize >= 3) {
                renderer.flexColumns.getOrNull(2)
                    ?.musicResponsiveListItemFlexColumnRenderer
                    ?.text
            } else null

            SongItem(
                id = videoId,
                title = title,
                artists = artists,
                thumbnail = renderer.thumbnail?.musicThumbnailRenderer?.getThumbnailUrl() ?: "",
                explicit = renderer.badges?.any {
                    it.musicInlineBadgeRenderer?.icon?.iconType == "MUSIC_EXPLICIT_BADGE"
                } == true,
                chartPosition = thirdColumn?.runs?.firstOrNull()?.text?.toIntOrNull(),
                chartChange = thirdColumn?.runs?.getOrNull(1)?.text
            )
        } catch (e: Exception) {
            android.util.Log.e("YouTube", "Error converting chart item", e)
            null
        }
    }

    private fun convertMusicTwoRowItem(renderer: MusicTwoRowItemRenderer): YTItem? {
        return try {
            val title = renderer.title.runs?.firstOrNull()?.text ?: return null
            val thumbnail = renderer.thumbnailRenderer.musicThumbnailRenderer?.getThumbnailUrl() ?: ""
            when {
                renderer.isSong -> {
                    val videoId = renderer.navigationEndpoint?.watchEndpoint?.videoId
                        ?: renderer.thumbnailOverlay?.musicItemThumbnailOverlayRenderer?.content
                            ?.musicPlayButtonRenderer?.playNavigationEndpoint?.watchEndpoint?.videoId
                        ?: return null
                    val subtitleRuns = renderer.subtitle?.runs
                    val artists = subtitleRuns?.mapNotNull {
                        it.navigationEndpoint?.browseEndpoint?.browseId?.let { id ->
                            Artist(name = it.text, id = id)
                        }
                    } ?: emptyList()
                    SongItem(
                        id = videoId,
                        title = title,
                        artists = artists,
                        thumbnail = thumbnail,
                        explicit = renderer.subtitleBadges?.any {
                            it.musicInlineBadgeRenderer?.icon?.iconType == "MUSIC_EXPLICIT_BADGE"
                        } == true
                    )
                }
                renderer.isAlbum -> {
                    val browseId = renderer.navigationEndpoint?.browseEndpoint?.browseId ?: return null
                    val playlistId = renderer.thumbnailOverlay?.musicItemThumbnailOverlayRenderer?.content
                        ?.musicPlayButtonRenderer?.playNavigationEndpoint
                        ?.watchPlaylistEndpoint?.playlistId ?: ""
                    val subtitleRuns = renderer.subtitle?.runs
                    val artists = subtitleRuns?.oddElements()?.drop(1)?.mapNotNull {
                        it.navigationEndpoint?.browseEndpoint?.browseId?.let { id ->
                            Artist(name = it.text, id = id)
                        }
                    }
                    val year = subtitleRuns?.lastOrNull()?.text?.toIntOrNull()
                    AlbumItem(
                        browseId = browseId,
                        playlistId = playlistId,
                        title = title,
                        artists = artists,
                        year = year,
                        thumbnail = thumbnail,
                        explicit = renderer.subtitleBadges?.any {
                            it.musicInlineBadgeRenderer?.icon?.iconType == "MUSIC_EXPLICIT_BADGE"
                        } == true
                    )
                }
                renderer.isPlaylist || renderer.navigationEndpoint?.browseEndpoint?.browseId?.let {
                    it.startsWith("VL") || it.startsWith("PL") || it.startsWith("RD")
                } == true -> {
                    val playlistId = renderer.navigationEndpoint?.browseEndpoint?.browseId?.removePrefix("VL") ?: return null
                    val authorName = renderer.subtitle?.runs?.firstOrNull()?.text
                    val playEndpoint = renderer.thumbnailOverlay?.musicItemThumbnailOverlayRenderer?.content
                        ?.musicPlayButtonRenderer?.playNavigationEndpoint?.watchPlaylistEndpoint
                    PlaylistItem(
                        id = playlistId,
                        title = title,
                        author = authorName?.let { Artist(name = it, id = null) },
                        songCountText = null,
                        thumbnail = thumbnail,
                        playEndpoint = playEndpoint,
                        shuffleEndpoint = null,
                        radioEndpoint = null
                    )
                }
                else -> null
            }
        } catch (e: Exception) {
            android.util.Log.e("YouTube", "Error converting music two row item", e)
            null
        }
    }

    suspend fun musicHistory() = runCatching {
        val response = innerTube.browse(
            client = WEB_REMIX,
            browseId = "FEmusic_history",
            setLogin = true
        ).body<BrowseResponse>()

        HistoryPage(
            sections = response.contents?.singleColumnBrowseResultsRenderer?.tabs?.firstOrNull()
                ?.tabRenderer?.content?.sectionListRenderer?.contents
                ?.mapNotNull {
                    it.musicShelfRenderer?.let { musicShelfRenderer ->
                        HistoryPage.fromMusicShelfRenderer(musicShelfRenderer)
                    }
                }
        )
    }

    /**
     * Send a YouTube Music stats/playback or stats/watchtime ping.
     * SpatialFlow parity: must include Cookie + SAPISIDHASH Authorization + WEB_REMIX
     * Origin/Referer or YT Music will silently ignore history registration.
     */
    // BUGFIX (telemetry health monitoring): previously returned Unit - success/failure was only
    // ever logged internally here and invisible to every caller, so nothing in the app could
    // detect "history sync has been silently failing for a while" and react. Existing callers
    // that ignore the return value keep compiling and behaving exactly as before; this is purely
    // additive for the callers that now want it (YouTubeTelemetryManager).
    fun sendTelemetryPing(url: String): Boolean {
        try {
            if (url.isBlank()) return false
            // Always force music.youtube.com so history lands on YT Music, not main YT.
            val forcedUrl = url.replace("https://s.youtube.com", "https://music.youtube.com")
            val auth = currentPlaybackAuthState()
            val cookieValue = auth.cookie.orEmpty()
            if (cookieValue.isBlank()) {
                // Guest sessions cannot write YT Music history; skip quietly.
                return false
            }

            val origin = "https://music.youtube.com"
            val cookieMap = runCatching {
                unshoo.ianshulyadav.pixelmusic.innertube.utils.parseCookieString(cookieValue)
            }.getOrDefault(emptyMap())

            val builder = okhttp3.Request.Builder()
                .url(forcedUrl)
                .get()
                .header("Cookie", cookieValue)
                .header("User-Agent", YouTubeClient.WEB_REMIX.userAgent)
                .header("Origin", origin)
                .header("Referer", "$origin/")
                .header("X-Goog-Visitor-Id", auth.visitorData.orEmpty())
                .header("Accept", "*/*")
                .header("Accept-Language", "en-US,en;q=0.9")

            // SAPISIDHASH is required for authenticated history writes (SpatialFlow InnerTubeClient).
            val sapisid = cookieMap["SAPISID"] ?: cookieMap["__Secure-3PAPISID"]
            if (!sapisid.isNullOrBlank()) {
                val currentTime = System.currentTimeMillis() / 1000
                val sapisidHash = unshoo.ianshulyadav.pixelmusic.innertube.utils.sha1(
                    "$currentTime $sapisid $origin"
                )
                builder.header("Authorization", "SAPISIDHASH ${currentTime}_$sapisidHash")
            }

            val client = okhttp3.OkHttpClient.Builder()
                .connectTimeout(5, java.util.concurrent.TimeUnit.SECONDS)
                .readTimeout(8, java.util.concurrent.TimeUnit.SECONDS)
                .callTimeout(10, java.util.concurrent.TimeUnit.SECONDS)
                .retryOnConnectionFailure(true)
                .build()

            client.newCall(builder.build()).execute().use { response ->
                return if (!response.isSuccessful) {
                    android.util.Log.w(
                        "YouTubeTelemetry",
                        "Telemetry ping HTTP ${response.code} for ${forcedUrl.take(120)}"
                    )
                    false
                } else {
                    android.util.Log.d(
                        "YouTubeTelemetry",
                        "Telemetry ping OK (${response.code}) ${forcedUrl.take(100)}"
                    )
                    true
                }
            }
        } catch (e: Exception) {
            android.util.Log.w("YouTubeTelemetry", "Telemetry ping failed: ${e.message}")
            return false
        }
    }

    suspend fun likeVideo(videoId: String, like: Boolean) = runCatching {
        if (like)
            innerTube.likeVideo(WEB_REMIX, videoId)
        else
            innerTube.unlikeVideo(WEB_REMIX, videoId)
    }

    suspend fun dislikeVideo(videoId: String, dislike: Boolean) = runCatching {
        if (dislike)
            innerTube.dislikeVideo(WEB_REMIX, videoId)
        else
            innerTube.unlikeVideo(WEB_REMIX, videoId)
    }


    suspend fun likePlaylist(playlistId: String, like: Boolean) = runCatching {
        if (like)
            innerTube.likePlaylist(WEB_REMIX, playlistId)
        else
            innerTube.unlikePlaylist(WEB_REMIX, playlistId)
    }

    suspend fun subscribeChannel(channelId: String, subscribe: Boolean): Result<Unit> = runCatching {
        if (subscribe)
            innerTube.subscribeChannel(WEB_REMIX, channelId)
        else
            innerTube.unsubscribeChannel(WEB_REMIX, channelId)
        Unit
    }

    suspend fun getChannelId(browseId: String): String {
        artist(browseId).onSuccess {
            return it.artist.channelId ?: ""
        }
        return ""
    }

    suspend fun addToPlaylist(playlistId: String, videoId: String) = runCatching {
        innerTube
            .addToPlaylist(WEB_REMIX, playlistId, videoId)
            .body<AddItemYouTubePlaylistResponse>()
            .playlistEditResults
            .firstOrNull()
            ?.playlistEditVideoAddedResultData
            ?.setVideoId
    }

    suspend fun addPlaylistToPlaylist(playlistId: String, addPlaylistId: String) = runCatching {
        innerTube.addPlaylistToPlaylist(WEB_REMIX, playlistId, addPlaylistId)
    }

    suspend fun playlistEntrySetVideoIds(playlistId: String, videoId: String) = runCatching {
        val setVideoIds = mutableListOf<String>()

        fun collectSetVideoIds(songs: List<SongItem>) {
            setVideoIds += songs
                .asSequence()
                .filter { song -> song.id == videoId }
                .mapNotNull(SongItem::setVideoId)
                .toList()
        }

        val playlistPage = playlist(playlistId).getOrThrow()
        collectSetVideoIds(playlistPage.songs)

        var continuation = playlistPage.songsContinuation?.takeUnless(String::isBlank)
            ?: playlistPage.continuation?.takeUnless(String::isBlank)
        while (continuation != null) {
            val continuationPage = playlistContinuation(continuation).getOrThrow()
            collectSetVideoIds(continuationPage.songs)
            continuation = continuationPage.continuation?.takeUnless(String::isBlank)
        }

        setVideoIds.distinct()
    }

    suspend fun removeFromPlaylist(playlistId: String, videoId: String, setVideoId: String) = runCatching {
        innerTube.removeFromPlaylist(WEB_REMIX, playlistId, videoId, setVideoId)
    }

    suspend fun moveSongPlaylist(playlistId: String, setVideoId: String, successorSetVideoId: String?) = runCatching {
        innerTube.moveSongPlaylist(WEB_REMIX, playlistId, setVideoId, successorSetVideoId)
    }

    suspend fun createPlaylist(title: String) = runCatching {
        innerTube.createPlaylist(WEB_REMIX, title).body<CreatePlaylistResponse>().playlistId
    }

    suspend fun renamePlaylist(playlistId: String, name: String) = runCatching {
        innerTube.renamePlaylist(WEB_REMIX, playlistId, name)
    }

    suspend fun deletePlaylist(playlistId: String) = runCatching {
        innerTube.deletePlaylist(WEB_REMIX, playlistId)
    }

    suspend fun player(
        videoId: String,
        playlistId: String? = null,
        client: YouTubeClient,
        signatureTimestamp: Int? = null,
        poToken: String? = null,
        setLogin: Boolean = true,
        authState: PlaybackAuthState = currentPlaybackAuthState(),
    ): Result<PlayerResponse> = runCatching {
        val botGuardTokens = if (authState.webClientPoTokenEnabled) {
            val sessionId = authState.visitorData ?: authState.dataSyncId ?: authState.sessionId
            if (!sessionId.isNullOrBlank()) {
                BotGuardTokenGenerator.mintToken(videoId, sessionId)
            } else {
                null
            }
        } else {
            null
        }
        val resolvedPoToken = poToken
            ?: botGuardTokens?.playerToken
            ?: resolvePlayerPoToken(client, poToken, authState)
        val requestAuthState = if (botGuardTokens != null) {
            authState.copy(poTokenPlayer = botGuardTokens.playerToken, poTokenGvs = botGuardTokens.sessionToken)
        } else {
            authState
        }
        innerTube.player(
            client = client,
            videoId = videoId,
            playlistId = playlistId,
            signatureTimestamp = signatureTimestamp,
            poToken = resolvedPoToken,
            setLogin = setLogin,
            authState = requestAuthState,
        ).body<PlayerResponse>()
    }

    suspend fun registerPlayback(
        playlistId: String? = null,
        playbackTracking: String,
        videoId: String? = null,
        authState: PlaybackAuthState = currentPlaybackAuthState(),
    ) = runCatching {
        val cpn = (1..16).map {
            "abcdefghijklmnopqrstuvwxyzABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789-_"[Random.Default.nextInt(
                0,
                64
            )]
        }.joinToString("")

        val playbackUrl = playbackTracking.replace(
            "https://s.youtube.com",
            "https://music.youtube.com",
        )

        val botGuardTokens = if (authState.webClientPoTokenEnabled && !videoId.isNullOrBlank()) {
            val sessionId = authState.visitorData ?: authState.dataSyncId ?: authState.sessionId
            if (!sessionId.isNullOrBlank()) BotGuardTokenGenerator.mintToken(videoId, sessionId) else null
        } else {
            null
        }
        val requestAuthState = if (botGuardTokens != null) {
            authState.copy(poTokenPlayer = botGuardTokens.playerToken, poTokenGvs = botGuardTokens.sessionToken)
        } else {
            authState
        }
        innerTube.registerPlayback(
            url = playbackUrl,
            playlistId = playlistId,
            cpn = cpn,
            poToken = botGuardTokens?.sessionToken ?: resolveGvsPoToken(requestAuthState),
            authState = requestAuthState,
        )
    }

    suspend fun next(
        endpoint: WatchEndpoint,
        continuation: String? = null,
        followAutomixPreview: Boolean = true,
    ): Result<NextResult> = runCatching {
        val forceAnon = !personalizedQueueEnabled
        val response = innerTube.next(
            WEB_REMIX,
            endpoint.videoId,
            endpoint.playlistId,
            endpoint.playlistSetVideoId,
            endpoint.index,
            endpoint.params,
            continuation,
            forceAnonymous = forceAnon
        ).body<NextResponse>()
        val playlistPanelRenderer = response.continuationContents?.playlistPanelContinuation
            ?: response.contents.singleColumnMusicWatchNextResultsRenderer?.tabbedRenderer
                ?.watchNextTabbedResultsRenderer?.tabs?.get(0)?.tabRenderer?.content?.musicQueueRenderer
                ?.content?.playlistPanelRenderer!!
        val title = response.contents.singleColumnMusicWatchNextResultsRenderer?.tabbedRenderer
            ?.watchNextTabbedResultsRenderer?.tabs?.get(0)?.tabRenderer?.content?.musicQueueRenderer
            ?.header?.musicQueueHeaderRenderer?.subtitle?.runs?.firstOrNull()?.text
        val items = playlistPanelRenderer.contents.mapNotNull { content ->
            content.playlistPanelVideoRenderer
                ?.let(NextPage::fromPlaylistPanelVideoRenderer)
                ?.let { it to content.playlistPanelVideoRenderer.selected }
        }
        val songs = items.map { it.first }
        val currentIndex = items.indexOfFirst { it.second }.takeIf { it != -1 }

        if (followAutomixPreview) {
            // Keep automix opt-in so ordered playlist queues can page through their own continuation first.
            playlistPanelRenderer.contents.lastOrNull()?.automixPreviewVideoRenderer?.content?.automixPlaylistVideoRenderer?.navigationEndpoint?.watchPlaylistEndpoint?.let { watchPlaylistEndpoint ->
                return@runCatching next(watchPlaylistEndpoint).getOrThrow().let { result ->
                    result.copy(
                        title = title,
                        items = songs + result.items,
                        lyricsEndpoint = response.contents.singleColumnMusicWatchNextResultsRenderer?.tabbedRenderer?.watchNextTabbedResultsRenderer?.tabs?.getOrNull(1)?.tabRenderer?.endpoint?.browseEndpoint,
                        relatedEndpoint = response.contents.singleColumnMusicWatchNextResultsRenderer?.tabbedRenderer?.watchNextTabbedResultsRenderer?.tabs?.getOrNull(2)?.tabRenderer?.endpoint?.browseEndpoint,
                        currentIndex = currentIndex,
                        endpoint = watchPlaylistEndpoint
                    )
                }
            }
        }
        NextResult(
            title = title,
            items = songs,
            currentIndex = currentIndex,
            lyricsEndpoint = response.contents.singleColumnMusicWatchNextResultsRenderer?.tabbedRenderer?.watchNextTabbedResultsRenderer?.tabs?.getOrNull(1)?.tabRenderer?.endpoint?.browseEndpoint,
            relatedEndpoint = response.contents.singleColumnMusicWatchNextResultsRenderer?.tabbedRenderer?.watchNextTabbedResultsRenderer?.tabs?.getOrNull(2)?.tabRenderer?.endpoint?.browseEndpoint,
            continuation = playlistPanelRenderer.continuations?.getContinuation(),
            endpoint = endpoint
        )
    }.onFailure { if (it is kotlinx.coroutines.CancellationException) throw it }

    suspend fun lyrics(endpoint: BrowseEndpoint): Result<String?> = runCatching {
        val response = innerTube.browse(WEB_REMIX, endpoint.browseId, endpoint.params).body<BrowseResponse>()
        response.contents?.sectionListRenderer?.contents?.firstOrNull()?.musicDescriptionShelfRenderer?.description?.runs?.firstOrNull()?.text
    }

    suspend fun related(endpoint: BrowseEndpoint): Result<RelatedPage> = runCatching {
        val response = innerTube.browse(WEB_REMIX, endpoint.browseId).body<BrowseResponse>()
        val songs = mutableListOf<SongItem>()
        val albums = mutableListOf<AlbumItem>()
        val artists = mutableListOf<ArtistItem>()
        val playlists = mutableListOf<PlaylistItem>()
        response.contents?.sectionListRenderer?.contents?.forEach { sectionContent ->
            sectionContent.musicCarouselShelfRenderer?.contents?.forEach { content ->
                when (val item = content.musicResponsiveListItemRenderer?.let(RelatedPage.Companion::fromMusicResponsiveListItemRenderer)
                    ?: content.musicTwoRowItemRenderer?.let(RelatedPage.Companion::fromMusicTwoRowItemRenderer)) {
                    is SongItem -> if (content.musicResponsiveListItemRenderer?.overlay
                            ?.musicItemThumbnailOverlayRenderer?.content
                            ?.musicPlayButtonRenderer?.playNavigationEndpoint
                            ?.watchEndpoint?.watchEndpointMusicSupportedConfigs
                            ?.watchEndpointMusicConfig?.musicVideoType == MUSIC_VIDEO_TYPE_ATV
                    ) songs.add(item)

                    is AlbumItem -> albums.add(item)
                    is ArtistItem -> artists.add(item)
                    is PlaylistItem -> playlists.add(item)
                    null -> {}
                }
            }
        }
        RelatedPage(songs, albums, artists, playlists)
    }
    suspend fun queue(videoIds: List<String>? = null, playlistId: String? = null): Result<List<SongItem>> = runCatching {
        if (videoIds != null) {
            assert(videoIds.size <= MAX_GET_QUEUE_SIZE) // Max video limit
        }
        innerTube.getQueue(WEB_REMIX, videoIds, playlistId).body<GetQueueResponse>().queueDatas
            .mapNotNull {
                it.content.playlistPanelVideoRenderer?.let { renderer ->
                    NextPage.fromPlaylistPanelVideoRenderer(renderer)
                }
            }
    }

    suspend fun song(videoId: String): Result<SongItem> = runCatching {
        val queueItem = queue(listOf(videoId)).getOrNull()?.firstOrNull { it.id == videoId }
        if (queueItem != null) return@runCatching queueItem

        val nextResult = next(WatchEndpoint(videoId = videoId), followAutomixPreview = false).getOrThrow()
        nextResult.items.firstOrNull { it.id == videoId }
            ?: nextResult.items.firstOrNull()
            ?: throw NoSuchElementException("Song not found for videoId $videoId")
    }

    suspend fun transcript(videoId: String): Result<String> = runCatching {
        val response = innerTube.getTranscript(WEB, videoId).body<GetTranscriptResponse>()
        response.actions?.firstOrNull()?.updateEngagementPanelAction?.content?.transcriptRenderer?.body?.transcriptBodyRenderer?.cueGroups?.joinToString(separator = "\n") { group ->
            val time = group.transcriptCueGroupRenderer.cues[0].transcriptCueRenderer.startOffsetMs
            val text = group.transcriptCueGroupRenderer.cues[0].transcriptCueRenderer.cue.simpleText
                .trim('♪')
                .trim(' ')
            "[%02d:%02d.%03d]$text".format(time / 60000, (time / 1000) % 60, time % 1000)
        }!!
    }

    suspend fun visitorData(): Result<String> = runCatching {
        Json.parseToJsonElement(innerTube.getSwJsData().bodyAsText().substring(5))
            .jsonArray[0]
            .jsonArray[2]
            .jsonArray.first {
                (it as? JsonPrimitive)?.contentOrNull?.let { candidate ->
                    VISITOR_DATA_REGEX.containsMatchIn(candidate)
                } ?: false
            }
            .jsonPrimitive.content
    }

    suspend fun accountInfo(): Result<AccountInfo> = runCatching {
        val response = innerTube.accountMenu(WEB_REMIX).body<AccountMenuResponse>()
        val accountInfo = response.actions.firstOrNull()
            ?.openPopupAction?.popup?.multiPageMenuRenderer
            ?.header?.activeAccountHeaderRenderer
            ?.toAccountInfo()
        accountInfo ?: throw IllegalStateException("Failed to get account info - user may not be logged in")
    }

    suspend fun getMediaInfo(videoId: String): Result<MediaInfo> = runCatching {
        return innerTube.getMediaInfo(videoId)
    }

    @JvmInline
    value class SearchFilter(val value: String) {
        companion object {
            val FILTER_SONG = SearchFilter("EgWKAQIIAWoKEAkQBRAKEAMQBA%3D%3D")
            val FILTER_VIDEO = SearchFilter("EgWKAQIQAWoKEAkQChAFEAMQBA%3D%3D")
            val FILTER_ALBUM = SearchFilter("EgWKAQIYAWoKEAkQChAFEAMQBA%3D%3D")
            val FILTER_ARTIST = SearchFilter("EgWKAQIgAWoKEAkQChAFEAMQBA%3D%3D")
            val FILTER_FEATURED_PLAYLIST = SearchFilter("EgeKAQQoADgBagwQDhAKEAMQBRAJEAQ%3D")
            val FILTER_COMMUNITY_PLAYLIST = SearchFilter("EgeKAQQoAEABagoQAxAEEAoQCRAF")
        }
    }

    @JvmInline
    value class LibraryFilter(val value: String) {
        companion object {
            val FILTER_RECENT_ACTIVITY = LibraryFilter("4qmFsgIrEhdGRW11c2ljX2xpYnJhcnlfbGFuZGluZxoQZ2dNR0tnUUlCaEFCb0FZQg%3D%3D")
            val FILTER_RECENTLY_PLAYED = LibraryFilter("4qmFsgIrEhdGRW11c2ljX2xpYnJhcnlfbGFuZGluZxoQZ2dNR0tnUUlCUkFCb0FZQg%3D%3D")
            val FILTER_PLAYLISTS_ALPHABETICAL = LibraryFilter("4qmFsgIrEhdGRW11c2ljX2xpa2VkX3BsYXlsaXN0cxoQZ2dNR0tnUUlBUkFBb0FZQg%3D%3D")
            val FILTER_PLAYLISTS_RECENTLY_SAVED = LibraryFilter("4qmFsgIrEhdGRW11c2ljX2xpa2VkX3BsYXlsaXN0cxoQZ2dNR0tnUUlBQkFCb0FZQg%3D%3D")
        }
    }

    const val MAX_GET_QUEUE_SIZE = 1000

    private val VISITOR_DATA_REGEX = Regex("^Cg[t|s]")
}

internal fun playlistContinuationPageFromResponse(response: BrowseResponse): PlaylistContinuationPage {
    val appendedContents = response.onResponseReceivedActions
        ?.firstOrNull()
        ?.appendContinuationItemsAction
        ?.continuationItems
        .orEmpty()

    val candidates = listOf(
        PlaylistContinuationCandidate(
            contents = buildList {
                response.continuationContents?.sectionListContinuation?.contents
                    .orEmpty()
                    .forEach { sectionContent ->
                        addAll(sectionContent.musicPlaylistShelfRenderer?.contents.orEmpty())
                    }
                addAll(appendedContents)
            },
            continuation = response.continuationContents
                ?.sectionListContinuation
                ?.continuations
                ?.getContinuation()
                ?: appendedContents.getContinuation()
        ),
        PlaylistContinuationCandidate(
            contents = response.continuationContents
                ?.musicPlaylistShelfContinuation
                ?.contents
                .orEmpty(),
            continuation = response.continuationContents
                ?.musicPlaylistShelfContinuation
                ?.continuations
                ?.getContinuation()
        ),
        PlaylistContinuationCandidate(
            contents = response.continuationContents
                ?.musicShelfContinuation
                ?.contents
                .orEmpty(),
            continuation = response.continuationContents
                ?.musicShelfContinuation
                ?.continuations
                ?.getContinuation()
        ),
        PlaylistContinuationCandidate(
            contents = appendedContents,
            continuation = appendedContents.getContinuation()
        )
    ).map { candidate ->
        candidate.copy(
            songs = candidate.contents
                .mapNotNull(MusicShelfRenderer.Content::musicResponsiveListItemRenderer)
                .mapNotNull(PlaylistPage::fromMusicResponsiveListItemRenderer)
        )
    }

    val selectedCandidate = candidates.firstOrNull { it.songs.isNotEmpty() }
        ?: candidates.firstOrNull { it.contents.isNotEmpty() }

    return PlaylistContinuationPage(
        songs = selectedCandidate?.songs.orEmpty(),
        continuation = selectedCandidate?.continuation?.takeUnless(String::isBlank)
    )
}

private data class PlaylistContinuationCandidate(
    val contents: List<MusicShelfRenderer.Content>,
    val continuation: String?,
    val songs: List<SongItem> = emptyList(),
)
