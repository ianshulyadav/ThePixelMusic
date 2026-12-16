package com.unshoo.pixelmusic.presentation.viewmodel

import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import org.junit.jupiter.api.Test
import unshoo.ianshulyadav.pixelmusic.innertube.models.AlbumItem
import unshoo.ianshulyadav.pixelmusic.innertube.models.BrowseEndpoint
import unshoo.ianshulyadav.pixelmusic.innertube.models.SectionListRenderer
import unshoo.ianshulyadav.pixelmusic.innertube.models.YTItem
import unshoo.ianshulyadav.pixelmusic.innertube.pages.ArtistItemsContinuationPage
import unshoo.ianshulyadav.pixelmusic.innertube.pages.ArtistItemsPage
import unshoo.ianshulyadav.pixelmusic.innertube.pages.ArtistPage
import unshoo.ianshulyadav.pixelmusic.innertube.pages.ArtistSection

class ArtistCatalogTest {
    private val json = Json { ignoreUnknownKeys = true }

    @Test
    fun `localized albums with no overlay remain accessible beside singles and related artists`() {
        val sections = ArtistPage.fromSections(json.decodeFromString<List<SectionListRenderer.Content>>("""
            [
              {"itemSectionRenderer":{"contents":[{"musicCarouselShelfRenderer":{
                "header":{"musicCarouselShelfBasicHeaderRenderer":{"title":{"runs":[
                  {"text":"Álbumes","navigationEndpoint":{"browseEndpoint":{"browseId":"albums","params":"all"}}}
                ]}}},
                "contents":[{"musicTwoRowItemRenderer":{
                  "title":{"runs":[{"text":"First record"}]},
                  "subtitle":{"runs":[{"text":"2020"}]},
                  "navigationEndpoint":{"browseEndpoint":{"browseId":"MPREb_first"}}
                }}]
              }}]}},
              {"musicCarouselShelfRenderer":{
                "header":{"musicCarouselShelfBasicHeaderRenderer":{"title":{"runs":[{"text":"Releases"}]}}},
                "contents":[
                  {"musicTwoRowItemRenderer":{
                    "title":{"runs":[{"text":"First record"}]},
                    "navigationEndpoint":{"browseEndpoint":{"browseId":"MPREb_first"}}
                  }},
                  {"musicTwoRowItemRenderer":{
                    "title":{"runs":[{"text":"Short release"}]},
                    "subtitle":{"runs":[{"text":"EP"},{"text":" • "},{"text":"2025"}]},
                    "navigationEndpoint":{"browseEndpoint":{"browseId":"MPREb_ep"}}
                  }},
                  {"musicTwoRowItemRenderer":{
                    "title":{"runs":[{"text":"Second record"}]},
                    "navigationEndpoint":{"browseEndpoint":{"browseId":"MPREb_second"}}
                  }}
                ]
              }},
              {"musicCarouselShelfRenderer":{"contents":[{"musicTwoRowItemRenderer":{
                "title":{"runs":[{"text":"Another artist"}]},
                "navigationEndpoint":{"browseEndpoint":{"browseId":"UCother"}}
              }}]}}
            ]
        """))
        assertThat(sections.first().moreEndpoint).isEqualTo(BrowseEndpoint("albums", "all"))
        val state = ArtistDetailUiState().withCatalog(sections)
        assertThat(state.albumSections.map { it.title }).containsExactly("First record", "Second record").inOrder()
        assertThat(state.singlesAndEPs.single().title).isEqualTo("Short release")
        assertThat(state.latestRelease?.year).isEqualTo(2025)
        assertThat(state.relatedArtists.single().id).isEqualTo("UCother")
    }

    @Test
    fun `top songs missing duration and carousel videos stay in separate categories`() {
        val sections = ArtistPage.fromSections(json.decodeFromString<List<SectionListRenderer.Content>>("""
            [
              {"musicShelfRenderer":{"title":{"runs":[{"text":"Canciones"}]},"contents":[
                {"musicResponsiveListItemRenderer":{"playlistItemData":{"videoId":"track"},
                 "flexColumns":[{"musicResponsiveListItemFlexColumnRenderer":{"text":{"runs":[{"text":"Song"}]}}}]}}
              ]}},
              {"musicCarouselShelfRenderer":{
                "header":{"musicCarouselShelfBasicHeaderRenderer":{"title":{"runs":[{"text":"Videos"}]}}},
                "contents":[{"musicTwoRowItemRenderer":{"title":{"runs":[{"text":"Clip"}]},
                 "navigationEndpoint":{"watchEndpoint":{"videoId":"video"}}}}]
              }}
            ]
        """))
        val state = ArtistDetailUiState().withCatalog(sections)
        assertThat(state.popularSongs.single().title).isEqualTo("Song")
        assertThat(state.videos.single().title).isEqualTo("Clip")
    }

    @Test
    fun `a grid without a see all button can continue directly`() = runTest {
        val contents = json.decodeFromString<List<SectionListRenderer.Content>>("""
            [{"gridRenderer":{"items":[
                {"musicTwoRowItemRenderer":{"title":{"runs":[{"text":"Record"}]},
                 "navigationEndpoint":{"browseEndpoint":{"browseId":"MPREb_first"}}}},
                {"continuationItemRenderer":{"continuationEndpoint":{"continuationCommand":{"token":"more"}}}}
            ]}}]
        """)
        val grid = ArtistPage.fromSections(contents).single()
        val results = grid.items.toMutableList()
        expandArtistCategory(
            grid.moreEndpoint, grid.continuation,
            first = { error("Grid already loaded") },
            next = { token ->
                assertThat(token).isEqualTo("more")
                val second = (grid.items.single() as AlbumItem).copy(browseId = "MPREb_next", id = "MPREb_next")
                Result.success(ArtistItemsContinuationPage(listOf(second), null))
            },
            onPage = { results.addAll(it) }
        )
        assertThat(results.map { it.id }).containsExactly("MPREb_first", "MPREb_next").inOrder()
    }

    @Test
    fun `a repeated continuation stops and duplicated releases are shown once`() = runTest {
        val calls = mutableListOf<String>()
        val all = mutableListOf<YTItem>()
        val release = AlbumItem("MPRE1", "", title = "Record", artists = null, thumbnail = "")
        val endpoint = BrowseEndpoint("all")
        expandArtistCategory(
            endpoint,
            first = { Result.success(ArtistItemsPage("Albums", listOf(release), "one")) },
            next = { cursor ->
                calls += cursor
                Result.success(ArtistItemsContinuationPage(
                    listOf(release, release.copy(browseId = "MPRE2", id = "MPRE2")), "two"
                ))
            },
            onPage = { all.addAll(it) }
        )
        assertThat(calls).containsExactly("one", "two").inOrder()
        val section = ArtistSection("Albums", all, endpoint)
        val view = ArtistDetailUiState().withCatalog(listOf(section))
        assertThat(view.albumSections.map { it.browseId }).containsExactly("MPRE1", "MPRE2")
    }
}
