package com.unshoo.pixelmusic.data.remote.youtube

import com.unshoo.pixelmusic.data.model.SearchFilterType
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import unshoo.ianshulyadav.pixelmusic.innertube.YouTube
import unshoo.ianshulyadav.pixelmusic.innertube.models.AlbumItem
import unshoo.ianshulyadav.pixelmusic.innertube.models.ArtistItem
import unshoo.ianshulyadav.pixelmusic.innertube.models.PlaylistItem
import unshoo.ianshulyadav.pixelmusic.innertube.models.SongItem
import unshoo.ianshulyadav.pixelmusic.innertube.models.YTItem

internal object YouTubeMusicSearch {
    data class Page(val items: List<YTItem>, val continuations: List<String>)

    suspend fun firstPage(query: String, filter: SearchFilterType, hideVideos: Boolean): Page {
        if (filter == SearchFilterType.ALL) {
            val summary = YouTube.searchSummary(query).getOrNull()
            val rankedItems = summary?.summaries.orEmpty().flatMap { it.items }
            val rankedPage = page(rankedItems, emptyList(), filter, hideVideos)
            if (rankedPage.items.isNotEmpty()) return rankedPage

            val songs = YouTube.search(query, YouTube.SearchFilter.FILTER_SONG).getOrThrow()
            val songPage = page(songs.items, listOfNotNull(songs.continuation), filter, hideVideos)
            if (hideVideos || songPage.items.isNotEmpty()) return songPage

            val videos = YouTube.search(query, YouTube.SearchFilter.FILTER_VIDEO).getOrThrow()
            return page(videos.items, listOfNotNull(videos.continuation), filter, false)
        }

        if (filter == SearchFilterType.PLAYLISTS) return coroutineScope {
            val featured = async { YouTube.search(query, YouTube.SearchFilter.FILTER_FEATURED_PLAYLIST) }
            val community = async { YouTube.search(query, YouTube.SearchFilter.FILTER_COMMUNITY_PLAYLIST) }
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
        val result = YouTube.search(query, remoteFilter).getOrThrow()
        return page(result.items, listOfNotNull(result.continuation), filter, hideVideos)
    }

    suspend fun nextPage(tokens: List<String>, filter: SearchFilterType, hideVideos: Boolean): Page = coroutineScope {
        val requests = tokens.map { token -> async { token to YouTube.searchContinuation(token) } }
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
        page(items, nextTokens, filter, hideVideos)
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
