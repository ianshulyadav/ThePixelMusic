package com.unshoo.pixelmusic.data.remote.youtube

import com.unshoo.pixelmusic.data.model.SearchFilterType
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import unshoo.ianshulyadav.pixelmusic.innertube.YouTube
import unshoo.ianshulyadav.pixelmusic.innertube.models.AlbumItem
import unshoo.ianshulyadav.pixelmusic.innertube.models.ArtistItem
import unshoo.ianshulyadav.pixelmusic.innertube.models.PlaylistItem
import unshoo.ianshulyadav.pixelmusic.innertube.models.SearchEndpoint
import unshoo.ianshulyadav.pixelmusic.innertube.models.SongItem
import unshoo.ianshulyadav.pixelmusic.innertube.models.YTItem
import unshoo.ianshulyadav.pixelmusic.innertube.pages.SearchSummaryPage

internal object YouTubeMusicSearch {
    data class Page(
        val items: List<YTItem>,
        val continuations: List<String>,
        val moreSearches: List<SearchEndpoint> = emptyList(),
    )

    suspend fun firstPage(query: String, filter: SearchFilterType, hideVideos: Boolean, accountKey: String? = null): Page {
        if (filter == SearchFilterType.ALL) {
            val summary = YouTube.searchSummary(query, accountKey).getOrNull()
                ?: if (accountKey != null) YouTube.searchSummary(query, null).getOrNull() else null
            if (summary != null) rankedPage(query, summary, hideVideos).takeIf { it.items.isNotEmpty() }?.let { return it }

            val songs = YouTube.searchMore(query, YouTube.SearchFilter.FILTER_SONG.value, accountKey).getOrThrow()
            val songPage = page(songs.items, listOfNotNull(songs.continuation), filter, hideVideos)
            if (hideVideos || songPage.items.isNotEmpty()) return songPage

            val videos = YouTube.searchMore(query, YouTube.SearchFilter.FILTER_VIDEO.value, accountKey).getOrThrow()
            return page(videos.items, listOfNotNull(videos.continuation), filter, false)
        }

        if (filter == SearchFilterType.PLAYLISTS) return coroutineScope {
            val featured = async { YouTube.search(query, YouTube.SearchFilter.FILTER_FEATURED_PLAYLIST, accountKey) }
            val community = async { YouTube.search(query, YouTube.SearchFilter.FILTER_COMMUNITY_PLAYLIST, accountKey) }
            val results = listOf(featured.await(), community.await())
            val pages = results.mapNotNull { it.getOrNull() }
            if (pages.isEmpty()) results.first().getOrThrow()
            page(pages.flatMap { it.items }, pages.mapNotNull { it.continuation }, filter, hideVideos)
        }

        val remoteFilter = when (filter) {
            SearchFilterType.SONGS -> YouTube.SearchFilter.FILTER_SONG
            SearchFilterType.ARTISTS -> YouTube.SearchFilter.FILTER_ARTIST
            SearchFilterType.ALBUMS -> YouTube.SearchFilter.FILTER_ALBUM
            SearchFilterType.VIDEOS -> YouTube.SearchFilter.FILTER_VIDEO
            SearchFilterType.ALL, SearchFilterType.PLAYLISTS -> error("Handled above")
        }
        val result = YouTube.search(query, remoteFilter, accountKey).getOrThrow()
        return page(result.items, listOfNotNull(result.continuation), filter, hideVideos)
    }

    internal fun rankedPage(query: String, summary: SearchSummaryPage, hideVideos: Boolean): Page {
        val ranked = page(summary.summaries.flatMap { it.items }, summary.continuations, SearchFilterType.ALL, hideVideos)
        val more = summary.moreSearches.ifEmpty {
            if (ranked.continuations.isEmpty()) defaultSearches(query, hideVideos) else emptyList()
        }
        return ranked.copy(moreSearches = more)
    }

    private fun defaultSearches(query: String, hideVideos: Boolean): List<SearchEndpoint> = buildList {
        add(YouTube.SearchFilter.FILTER_SONG)
        if (!hideVideos) add(YouTube.SearchFilter.FILTER_VIDEO)
        add(YouTube.SearchFilter.FILTER_ALBUM)
        add(YouTube.SearchFilter.FILTER_ARTIST)
        add(YouTube.SearchFilter.FILTER_FEATURED_PLAYLIST)
        add(YouTube.SearchFilter.FILTER_COMMUNITY_PLAYLIST)
    }.map { SearchEndpoint(params = it.value, query = query) }

    suspend fun nextPage(
        tokens: List<String>,
        moreSearches: List<SearchEndpoint>,
        filter: SearchFilterType,
        hideVideos: Boolean,
        accountKey: String? = null,
    ): Page = coroutineScope {
        if (tokens.isEmpty()) {
            val responses = moreSearches.map { endpoint ->
                async { endpoint to YouTube.searchMore(endpoint.query, requireNotNull(endpoint.params), accountKey) }
            }.map { it.await() }
            val pages = responses.mapNotNull { (_, result) -> result.getOrNull() }
            return@coroutineScope page(pages.flatMap { it.items }, pages.mapNotNull { it.continuation }, filter, hideVideos)
                .copy(moreSearches = responses.filter { (_, result) -> result.isFailure }.map { (endpoint, _) -> endpoint })
        }

        val requests = tokens.map { token -> async { token to YouTube.searchContinuation(token, accountKey) } }
        val items = mutableListOf<YTItem>()
        val nextTokens = mutableListOf<String>()
        for (request in requests) {
            val (token, response) = request.await()
            val result = response.getOrNull()
            if (result != null) {
                items += result.items
                result.continuation?.takeUnless { it in tokens }?.let(nextTokens::add)
            } else {
                // Retry only the failed result stream the next time the user loads more.
                nextTokens += token
            }
        }
        page(items, nextTokens, filter, hideVideos).copy(moreSearches = moreSearches)
    }

    internal fun page(
        items: List<YTItem>,
        continuations: List<String>,
        filter: SearchFilterType,
        hideVideos: Boolean
    ): Page = Page(
        items.filter { item ->
            item.id.isNotBlank() && when (filter) {
                SearchFilterType.ALL -> item !is SongItem || !hideVideos || !item.isMusicVideo
                SearchFilterType.SONGS -> item is SongItem && (!hideVideos || !item.isMusicVideo)
                SearchFilterType.VIDEOS -> item is SongItem
                SearchFilterType.ARTISTS -> item is ArtistItem
                SearchFilterType.ALBUMS -> item is AlbumItem
                SearchFilterType.PLAYLISTS -> item is PlaylistItem
            }
        }.distinctBy { it::class to it.id },
        continuations.filter { it.isNotBlank() }.distinct()
    )
}
