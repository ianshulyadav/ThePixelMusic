package com.unshoo.pixelmusic.data.remote.youtube

import com.unshoo.pixelmusic.data.model.SearchFilterType
import com.unshoo.pixelmusic.utils.ContentFilterUtils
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

/**
 * Follows ArchiveTune's online search: the first summary shelf supplies Top Results, and
 * each category supplies its own server-ranked results. PixelMusic renders them in its
 * existing result list.
 * Reference: rukamori/ArchiveTune, OnlineSearchViewModel and OnlineSearchResult (GPL-3.0).
 */
internal object YouTubeMusicSearch {
    data class Page(val items: List<YTItem>, val continuations: List<String>)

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
        val isAll = filter == SearchFilterType.ALL
        val summary = if (isAll) async {
            YouTube.searchSummary(query, accountKey, exactQuery = true).rethrowCancellation()
        } else null
        val categories = (if (isAll) filters else mapOf(filter to filters.getValue(filter)))
            .filterKeys { !rules.hideVideos || it != SearchFilterType.VIDEOS }
            .flatMap { (type, categoryFilters) -> categoryFilters.map { type to it } }
        val responses = categories.map { (_, category) ->
            async { YouTube.search(query, category, accountKey, exactQuery = true).rethrowCancellation() }
        }.awaitAll()
        val summaryResponse = summary?.await()
        if (summaryResponse?.isSuccess != true && responses.none { it.isSuccess }) {
            responses.first().getOrThrow()
        }

        val categoryItems = categories.zip(responses).mapNotNull { (category, response) ->
            val page = response.getOrNull() ?: return@mapNotNull null
            val (type, remoteFilter) = category
            val items = visibleItems(page.items, type, rules)
            if (isAll) items.take(previewLimit(remoteFilter)) else items
        }
        if (!isAll) {
            var page = Page(
                categoryItems.flatten().distinctBy { it.id },
                responses.mapNotNull { it.getOrNull()?.continuation }.distinct(),
            )
            val visited = hashSetOf<List<String>>()
            while (page.items.isEmpty() && page.continuations.isNotEmpty() && visited.add(page.continuations)) {
                page = nextPage(page.continuations, filter, rules, accountKey)
            }
            return@coroutineScope page
        }
        val topItems = summaryResponse?.getOrNull()?.summaries.orEmpty()
            .firstNotNullOfOrNull { summaryShelf ->
                visibleItems(summaryShelf.items, filter, rules).takeIf { it.isNotEmpty() }
            }.orEmpty()
        allResults(topItems, categoryItems)
    }

    private fun previewLimit(category: SearchFilter): Int = when (category) {
        SearchFilter.FILTER_SONG, SearchFilter.FILTER_VIDEO -> 4
        else -> 12
    }

    internal fun allResults(topItems: List<YTItem>, categoryPreviews: List<List<YTItem>>): Page =
        Page((topItems.take(5) + categoryPreviews.flatten()).distinctBy { it.id }, emptyList())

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
