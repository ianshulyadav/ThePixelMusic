/*
 * ArchiveTune (2026)
 * © Chartreux Westia — github.com/ianshulyadav
 * GPL-3.0 License | Contributors: see git history
 * Do not remove or alter this notice. - Per GPL-3.0 Section 4 & Section 5
 */

package com.unshoo.pixelmusic.data.remote.youtube

import com.unshoo.pixelmusic.data.model.SearchFilterType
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
import unshoo.ianshulyadav.pixelmusic.innertube.search.SearchContentRules
import unshoo.ianshulyadav.pixelmusic.innertube.search.SearchPage
import unshoo.ianshulyadav.pixelmusic.innertube.search.applyRules

/**
 * Search backend behind the in-app search screen.
 *
 * Request flow (the part that made MetroList's search dependable):
 *
 * * `ALL` — **one** ranked request without `params`; that response is the page YouTube Music
 *   itself renders for the query (a "Top result" card + ranked shelves).
 * * category chips — one request per category with the matching `params`, used as a preview.
 * * paging — only ever driven by a continuation token the response returned; never invented.
 *
 * Content rules (Pure YT Music / hide videos, explicit filter, blocked words) are applied
 * **after** parsing by [applyRules]. They remove individual items and never remove a whole
 * category, which is what used to leave "All" with an empty page and no continuation.
 */
object YouTubeMusicSearch {

    private val categoryFilters = mapOf(
        SearchFilterType.SONGS to listOf(SearchFilter.FILTER_SONG),
        SearchFilterType.VIDEOS to listOf(SearchFilter.FILTER_VIDEO),
        SearchFilterType.ALBUMS to listOf(SearchFilter.FILTER_ALBUM),
        SearchFilterType.ARTISTS to listOf(SearchFilter.FILTER_ARTIST),
        SearchFilterType.PLAYLISTS to listOf(
            SearchFilter.FILTER_COMMUNITY_PLAYLIST,
            SearchFilter.FILTER_FEATURED_PLAYLIST,
        ),
    )

    /**
     * First page for [filter]. An empty page is a normal outcome (rendered as "no results"),
     * never an exception.
     */
    suspend fun firstPage(
        query: String,
        filter: SearchFilterType,
        rules: SearchContentRules,
        accountKey: String?,
    ): SearchPage = coroutineScope {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return@coroutineScope SearchPage.EMPTY

        if (filter == SearchFilterType.ALL) {
            return@coroutineScope rankedPage(trimmed, accountKey)?.applyRules(filter, rules) ?: SearchPage.EMPTY
        }

        categoryPage(trimmed, filter, rules, accountKey)
    }

    /** Next page for the current continuation tokens. */
    suspend fun nextPage(
        tokens: List<String>,
        filter: SearchFilterType,
        rules: SearchContentRules,
        accountKey: String?,
    ): SearchPage = coroutineScope {
        if (tokens.isEmpty()) return@coroutineScope SearchPage.EMPTY
        val responses = tokens.map { token ->
            async { YouTube.searchContinuation(token, accountKey = accountKey) }
        }.awaitAll()
        val pages = responses.mapNotNull { it.getOrNull() }
        if (pages.isEmpty()) return@coroutineScope SearchPage.EMPTY
        val nextTokens = pages.flatMap { it.continuations }.filterNot { it in tokens }
        mergePages(pages)
            .applyRules(filter, rules)
            .copy(continuations = nextTokens.distinct())
    }

    // ------------------------------------------------------------------ requests

    private suspend fun rankedPage(query: String, accountKey: String?): SearchPage? =
        runCatching {
            YouTube.searchPage(query, accountKey = accountKey, exactQuery = true).getOrThrow()
        }.getOrNull()

    private suspend fun categoryPage(
        query: String,
        filter: SearchFilterType,
        rules: SearchContentRules,
        accountKey: String?,
    ): SearchPage = coroutineScope {
        val params = categoryFilters[filter].orEmpty()
        if (params.isEmpty()) return@coroutineScope SearchPage.EMPTY

        val pages = params.map { param ->
            async { runCatching { YouTube.searchPage(query, params = param.value, accountKey = accountKey, exactQuery = true).getOrThrow() }.getOrNull() }
        }.awaitAll().filterNotNull()

        var page = mergePages(pages).applyRules(filter, rules)

        var guard = 0
        while (page.items.isEmpty() && page.continuations.isNotEmpty() && guard++ < 3) {
            page = nextPage(page.continuations, filter, rules, accountKey)
        }
        page
    }

    // ------------------------------------------------------------------ merging

    private fun mergePages(pages: List<SearchPage>): SearchPage {
        if (pages.isEmpty()) return SearchPage.EMPTY
        if (pages.size == 1) return pages.first()
        return SearchPage.fromSections(
            sections = pages.flatMap { it.sections },
            featured = pages.firstNotNullOfOrNull { it.featured },
            featureCardType = pages.firstNotNullOfOrNull { it.featureCardType },
            correctedQuery = pages.firstNotNullOfOrNull { it.correctedQuery },
            continuations = pages.flatMap { it.continuations }.distinct(),
        )
    }

    // ------------------------------------------------------------------ typed helpers

    fun songsOf(items: List<YTItem>): List<SongItem> = items.filterIsInstance<SongItem>()
    fun albumsOf(items: List<YTItem>): List<AlbumItem> = items.filterIsInstance<AlbumItem>()
    fun artistsOf(items: List<YTItem>): List<ArtistItem> = items.filterIsInstance<ArtistItem>()
    fun playlistsOf(items: List<YTItem>): List<PlaylistItem> = items.filterIsInstance<PlaylistItem>()
}
