package com.unshoo.pixelmusic.data

import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Test
import unshoo.ianshulyadav.pixelmusic.innertube.models.AlbumItem
import unshoo.ianshulyadav.pixelmusic.innertube.models.MusicResponsiveListItemRenderer
import unshoo.ianshulyadav.pixelmusic.innertube.models.SectionListRenderer
import unshoo.ianshulyadav.pixelmusic.innertube.pages.AlbumPage
import unshoo.ianshulyadav.pixelmusic.innertube.pages.LibraryPage

@OptIn(ExperimentalSerializationApi::class)
class YouTubeAlbumLibraryTest {
    private val json = Json { explicitNulls = false }

    @Test
    fun savedAlbumsCanAppearInNestedRowsAfterAnEmptyGrid() {
        val sections = json.decodeFromString<List<SectionListRenderer.Content>>(
            """[
                {"gridRenderer":{"items":[]}},
                {"itemSectionRenderer":{"contents":[{"musicResponsiveListItemRenderer":{
                    "flexColumns":[{"musicResponsiveListItemFlexColumnRenderer":{"text":{"runs":[{"text":"Album"}]}}}],
                    "navigationEndpoint":{"browseEndpoint":{"browseId":"MPREb_saved"}}
                }}]}}
            ]"""
        )

        val page = LibraryPage.fromSections(sections, continuation = "next")

        assertEquals(listOf("MPREb_saved"), page.items.filterIsInstance<AlbumItem>().map { it.browseId })
        assertEquals("next", page.continuation)
    }

    @Test
    fun tracksWithoutDurationStillCountTowardTheAlbum() {
        val renderer = json.decodeFromString<MusicResponsiveListItemRenderer>(
            """{
                "flexColumns":[{"musicResponsiveListItemFlexColumnRenderer":{"text":{"runs":[{"text":"Track"}]}}}],
                "playlistItemData":{"videoId":"track-id"}
            }"""
        )
        val listing = AlbumItem(browseId = "MPREb_saved", playlistId = "OLAK5uy_album", title = "Album", artists = null, thumbnail = "cover")

        assertEquals("track-id", AlbumPage.getSong(renderer, listing)?.id)
    }
}
