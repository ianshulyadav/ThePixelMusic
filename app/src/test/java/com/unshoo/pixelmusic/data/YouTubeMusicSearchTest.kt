package com.unshoo.pixelmusic.data

import com.unshoo.pixelmusic.data.model.SearchFilterType
import com.unshoo.pixelmusic.data.remote.youtube.YouTubeMusicSearch
import org.junit.Assert.assertEquals
import org.junit.Test
import unshoo.ianshulyadav.pixelmusic.innertube.models.ArtistItem
import unshoo.ianshulyadav.pixelmusic.innertube.models.SearchEndpoint
import unshoo.ianshulyadav.pixelmusic.innertube.models.SongItem
import unshoo.ianshulyadav.pixelmusic.innertube.pages.SearchSummary
import unshoo.ianshulyadav.pixelmusic.innertube.pages.SearchSummaryPage

class YouTubeMusicSearchTest {
    @Test
    fun rankedPageFiltersInvalidAndRepeatedIdsInOrder() {
        val first = song("first")
        val second = song("second")
        val page = YouTubeMusicSearch.page(
            listOf(song(""), first, first.copy(title = "Duplicate"), second),
            listOf("featured", "", "community", "featured"),
            SearchFilterType.ALL,
            hideVideos = true
        )

        assertEquals(listOf(first, second), page.items)
        assertEquals(listOf("featured", "community"), page.continuations)
    }

    @Test
    fun hiddenVideosAreExcludedFromSongsAndRetainedInTheVideosTab() {
        val video = song("video").copy(isVideo = true)
        val items = listOf(video, song("audio"))
        val songs = YouTubeMusicSearch.page(items, emptyList(), SearchFilterType.SONGS, hideVideos = true)
        val videos = YouTubeMusicSearch.page(listOf(video), emptyList(), SearchFilterType.VIDEOS, hideVideos = false)

        assertEquals(listOf("audio"), songs.items.map { it.id })
        assertEquals(listOf("video"), videos.items.map { it.id })
    }

    @Test
    fun allKeepsMixedRankingAndNativePaging() {
        val artist = ArtistItem(id = "artist", title = "Artist", thumbnail = null, shuffleEndpoint = null, radioEndpoint = null)
        val more = SearchEndpoint(params = "more-songs", query = "query")
        val summary = SearchSummaryPage(
            summaries = listOf(SearchSummary("Top", listOf(artist, song("top"))), SearchSummary("Songs", listOf(song("next")))),
            continuations = listOf("next-page"),
            moreSearches = listOf(more),
        )

        val result = YouTubeMusicSearch.rankedPage("query", summary, hideVideos = false)

        assertEquals(listOf(artist, song("top"), song("next")), result.items)
        assertEquals(listOf("next-page"), result.continuations)
        assertEquals(listOf(more), result.moreSearches)
    }

    private fun song(id: String) = SongItem(id = id, title = id, artists = emptyList(), thumbnail = "")
}
