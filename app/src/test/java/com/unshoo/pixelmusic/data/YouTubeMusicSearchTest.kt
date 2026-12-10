package com.unshoo.pixelmusic.data

import com.unshoo.pixelmusic.data.model.SearchFilterType
import com.unshoo.pixelmusic.data.remote.youtube.YouTubeMusicSearch
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test
import unshoo.ianshulyadav.pixelmusic.innertube.models.ArtistItem
import unshoo.ianshulyadav.pixelmusic.innertube.models.SongItem
import unshoo.ianshulyadav.pixelmusic.innertube.pages.SearchSummary
import unshoo.ianshulyadav.pixelmusic.innertube.pages.SearchSummaryPage

class YouTubeMusicSearchTest {
    @Test
    fun hidingVideosAlsoAppliesToDedicatedVideoSearch() = runTest {
        val page = YouTubeMusicSearch.firstPage(
            query = "query",
            filter = SearchFilterType.VIDEOS,
            rules = YouTubeMusicSearch.ContentRules(hideVideos = true),
            accountKey = null,
        )

        assertEquals(YouTubeMusicSearch.Page(emptyList(), emptyList()), page)
    }

    @Test
    fun allKeepsFeaturedSongFirstAndPreservesYouTubeShelfOrder() {
        val artist = ArtistItem(id = "artist", title = "Artist", thumbnail = null, shuffleEndpoint = null, radioEndpoint = null)
        val top = song("top")
        val next = song("next")
        val page = YouTubeMusicSearch.summaryPage(
            summary = SearchSummaryPage(
                summaries = listOf(
                    SearchSummary("Artists", listOf(artist)),
                    SearchSummary("Top results", listOf(top)),
                    SearchSummary("Songs", listOf(top.copy(title = "Duplicate"), next)),
                ),
                featuredSongId = top.id,
            ),
            rules = YouTubeMusicSearch.ContentRules(),
        )

        assertEquals(listOf(top, artist, next), page.items)
        assertEquals(top.id, page.featuredSongId)
    }

    @Test
    fun aBlockedFeaturedSongDoesNotAppearInTheAllResultsCard() {
        val blocked = song("blocked").copy(title = "blocked track")
        val visible = song("visible")
        val page = YouTubeMusicSearch.summaryPage(
            summary = SearchSummaryPage(listOf(SearchSummary("Top results", listOf(blocked, visible))), featuredSongId = blocked.id),
            rules = YouTubeMusicSearch.ContentRules(blockedWords = listOf("blocked")),
        )

        assertEquals(listOf(visible), page.items)
        assertEquals(null, page.featuredSongId)
    }

    @Test
    fun songsRespectContentSettingsAndKeepServerOrder() {
        val clean = song("clean")
        val video = song("video").copy(isVideo = true)
        val explicit = song("explicit").copy(explicit = true)
        val last = song("last")
        val result = YouTubeMusicSearch.visibleItems(
            listOf(song(""), clean, video, explicit, clean.copy(title = "Duplicate"), last),
            SearchFilterType.SONGS,
            YouTubeMusicSearch.ContentRules(hideVideos = true, hideExplicit = true),
        )

        assertEquals(listOf(clean, last), result)
    }

    private fun song(id: String) = SongItem(id = id, title = id, artists = emptyList(), thumbnail = "")
}
