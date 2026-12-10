package com.unshoo.pixelmusic.data.remote.youtube

import com.unshoo.pixelmusic.data.model.SearchFilterType
import com.unshoo.pixelmusic.utils.ContentFilterUtils
import unshoo.ianshulyadav.pixelmusic.innertube.pages.SearchSummaryPage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import unshoo.ianshulyadav.pixelmusic.innertube.YouTube
import unshoo.ianshulyadav.pixelmusic.innertube.YouTube.SearchFilter
import unshoo.ianshulyadav.pixelmusic.innertube.models.AlbumItem
import unshoo.ianshulyadav.pixelmusic.innertube.models.ArtistItem
import unshoo.ianshulyadav.pixelmusic.innertube.models.PlaylistItem
import unshoo.ianshulyadav.pixelmusic.innertube.models.SongItem
import unshoo.ianshulyadav.pixelmusic.innertube.models.YTItem
import unshoo.ianshulyadav.pixelmusic.innertube.models.filterExplicit
import unshoo.ianshulyadav.pixelmusic.innertube.models.filterVideo

internal object YouTubeMusicSearch {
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

    private val filters = mapOf(
        SearchFilterType.SONGS to listOf(SearchFilter.FILTER_SONG),
        SearchFilterType.VIDEOS to listOf(SearchFilter.FILTER_VIDEO),
        SearchFilterType.ALBUMS to listOf(SearchFilter.FILTER_ALBUM),
        SearchFilterType.ARTISTS to listOf(SearchFilter.FILTER_ARTIST),
        SearchFilterType.PLAYLISTS to listOf(
            SearchFilter.FILTER_COMMUNITY_PLAYLIST,
            SearchFilter.FILTER_FEATURED_PLAYLIST,
        ),
    )

    suspend fun firstPage(
        query: String,
        filter: SearchFilterType,
        rules: ContentRules,
        accountKey: String?,
    ): Page = coroutineScope {
        if (rules.hideVideos && filter == SearchFilterType.VIDEOS) {
            return@coroutineScope Page(emptyList(), emptyList())
        }
        if (filter == SearchFilterType.ALL) {
            val summary = YouTube.searchSummary(query, accountKey).getOrThrow()
            return@coroutineScope summaryPage(summary, rules)
        }

        val responses = filters.getValue(filter).map { category ->
            async { YouTube.search(query, category, accountKey).rethrowCancellation() }
        }.awaitAll()
        if (responses.none { it.isSuccess }) responses.first().getOrThrow()

        val pages = responses.mapNotNull { it.getOrNull() }
        var page = Page(
            visibleItems(pages.flatMap { it.items }, filter, rules),
            pages.mapNotNull { it.continuation }.distinct(),
        )
        val visited = hashSetOf<List<String>>()
        while (page.items.isEmpty() && page.continuations.isNotEmpty() && visited.add(page.continuations)) {
            page = nextPage(page.continuations, filter, rules, accountKey)
        }
        page
    }

    internal fun summaryPage(summary: SearchSummaryPage, rules: ContentRules): Page {
        val items = visibleItems(summary.summaries.flatMap { it.items }, SearchFilterType.ALL, rules)
        val featured = items.firstOrNull { it is SongItem && it.id == summary.featuredSongId }
        return Page(
            items = if (featured == null) items else listOf(featured) + items.filterNot { it.id == featured.id },
            continuations = emptyList(),
            featuredSongId = featured?.id,
        )
    }

    suspend fun nextPage(
        tokens: List<String>,
        filter: SearchFilterType,
        rules: ContentRules,
        accountKey: String?,
    ): Page = coroutineScope {
        val responses = tokens.map { token ->
            async { YouTube.searchContinuation(token, accountKey).rethrowCancellation() }
        }.awaitAll()
        val pages = responses.mapNotNull { it.getOrNull() }
        val nextTokens = tokens.zip(responses).mapNotNull { (token, response) ->
            if (response.isFailure) token else response.getOrThrow().continuation?.takeUnless { it in tokens }
        }
        Page(visibleItems(pages.flatMap { it.items }, filter, rules), nextTokens.distinct())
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
    }.filterExplicit(rules.hideExplicit).filterVideo(rules.hideVideos).filterNot(rules::blocks).distinctBy { it.id }

    private fun <T> Result<T>.rethrowCancellation(): Result<T> =
        onFailure { if (it is CancellationException) throw it }
}
