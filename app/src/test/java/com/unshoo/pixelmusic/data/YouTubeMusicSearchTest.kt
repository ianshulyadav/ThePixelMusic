package com.unshoo.pixelmusic.data

import com.unshoo.pixelmusic.data.model.SearchFilterType
import com.unshoo.pixelmusic.data.remote.youtube.YouTubeMusicSearch
import org.junit.Assert.assertEquals
import org.junit.Test
import unshoo.ianshulyadav.pixelmusic.innertube.models.SongItem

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

    private fun song(id: String) = SongItem(id = id, title = id, artists = emptyList(), thumbnail = "")
}
