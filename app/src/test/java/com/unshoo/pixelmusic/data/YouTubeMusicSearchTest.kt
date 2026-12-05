package com.unshoo.pixelmusic.data

import com.unshoo.pixelmusic.data.model.SearchFilterType
import com.unshoo.pixelmusic.data.remote.youtube.YouTubeMusicSearch
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test
import unshoo.ianshulyadav.pixelmusic.innertube.models.ArtistItem
import unshoo.ianshulyadav.pixelmusic.innertube.models.SongItem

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
    fun allKeepsTopResultsAndCategoryPreviewsInServerOrder() {
        val artist = ArtistItem(id = "artist", title = "Artist", thumbnail = null, shuffleEndpoint = null, radioEndpoint = null)
        val top = song("top")
        val next = song("next")
        val page = YouTubeMusicSearch.allResults(
            topItems = listOf(artist, top),
            categoryPreviews = listOf(listOf(top.copy(title = "Duplicate"), next), listOf(artist)),
        )

        assertEquals(listOf(artist, top, next), page.items)
        assertEquals(emptyList<String>(), page.continuations)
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
