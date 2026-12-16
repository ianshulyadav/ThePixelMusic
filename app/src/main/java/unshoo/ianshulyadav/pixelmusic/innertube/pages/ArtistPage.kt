/*
 * ArchiveTune (2026)
 * © Chartreux Westia — github.com/ianshulyadav
 * GPL-3.0 License | Contributors: see git history
 * Do not remove or alter this notice. - Per GPL-3.0 Section 4 & Section 5
 */





package unshoo.ianshulyadav.pixelmusic.innertube.pages

import unshoo.ianshulyadav.pixelmusic.innertube.models.ArtistItem
import unshoo.ianshulyadav.pixelmusic.innertube.models.BrowseEndpoint
import unshoo.ianshulyadav.pixelmusic.innertube.models.GridRenderer
import unshoo.ianshulyadav.pixelmusic.innertube.models.MusicCarouselShelfRenderer
import unshoo.ianshulyadav.pixelmusic.innertube.models.MusicShelfRenderer
import unshoo.ianshulyadav.pixelmusic.innertube.models.SectionListRenderer
import unshoo.ianshulyadav.pixelmusic.innertube.models.YTItem
import unshoo.ianshulyadav.pixelmusic.innertube.models.getContinuation

data class ArtistSection(
    val title: String,
    val items: List<YTItem>,
    val moreEndpoint: BrowseEndpoint?,
    val isTrackList: Boolean = false,
    val continuation: String? = null,
)

data class ArtistPage(
    val artist: ArtistItem,
    val sections: List<ArtistSection>,
    val description: String?,
) {
    companion object {
        fun fromSections(contents: List<SectionListRenderer.Content>): List<ArtistSection> = buildList<ArtistSection> {
            for (content in contents) {
                content.musicShelfRenderer?.let { add(fromMusicShelfRenderer(it)) }
                content.musicCarouselShelfRenderer?.let { add(fromMusicCarouselShelfRenderer(it)) }
                content.gridRenderer?.let { add(fromGrid(it)) }
                content.musicPlaylistShelfRenderer?.let { playlist ->
                    add(fromMusicShelfRenderer(MusicShelfRenderer(
                        contents = playlist.contents,
                        continuations = playlist.continuations
                    )))
                }
                content.itemSectionRenderer?.contents.orEmpty().forEach { nested ->
                    nested.musicShelfRenderer?.let { add(fromMusicShelfRenderer(it)) }
                    nested.musicCarouselShelfRenderer?.let { add(fromMusicCarouselShelfRenderer(it)) }
                    nested.gridRenderer?.let { add(fromGrid(it)) }
                    nested.musicResponsiveListItemRenderer?.let(ArtistItemsPage::fromMusicResponsiveListItemRenderer)
                        ?.let { add(ArtistSection("", listOf(it), null)) }
                }
            }
        }.filter { it.items.isNotEmpty() || it.moreEndpoint != null || !it.continuation.isNullOrBlank() }

        private fun fromGrid(grid: GridRenderer): ArtistSection {
            val title = grid.header?.gridHeaderRenderer?.title?.runs?.firstOrNull()
            return ArtistSection(
                title = title?.text.orEmpty(),
                items = grid.items.mapNotNull {
                    it.musicTwoRowItemRenderer?.let(ArtistItemsPage::fromMusicTwoRowItemRenderer)
                },
                moreEndpoint = title?.navigationEndpoint?.browseEndpoint,
                continuation = grid.continuations?.getContinuation() ?: grid.items.firstNotNullOfOrNull {
                    it.continuationItemRenderer?.continuationEndpoint?.continuationCommand?.token
                }
            )
        }

        private fun fromMusicShelfRenderer(renderer: MusicShelfRenderer): ArtistSection {
            val title = renderer.title?.runs?.firstOrNull()
            return ArtistSection(
                title = title?.text.orEmpty(),
                items = renderer.contents.orEmpty().mapNotNull {
                    it.musicTwoRowItemRenderer?.let(ArtistItemsPage::fromMusicTwoRowItemRenderer)
                        ?: it.musicResponsiveListItemRenderer?.let(ArtistItemsPage::fromMusicResponsiveListItemRenderer)
                },
                moreEndpoint = renderer.moreContentButton?.buttonRenderer?.navigationEndpoint?.browseEndpoint
                    ?: renderer.moreContentButton?.buttonRenderer?.command?.browseEndpoint
                    ?: title?.navigationEndpoint?.browseEndpoint ?: renderer.bottomEndpoint?.browseEndpoint,
                isTrackList = true,
                continuation = renderer.continuations?.getContinuation() ?: renderer.contents?.getContinuation()
            )
        }

        private fun fromMusicCarouselShelfRenderer(renderer: MusicCarouselShelfRenderer): ArtistSection {
            val header = renderer.header?.musicCarouselShelfBasicHeaderRenderer
            val title = header?.title?.runs?.firstOrNull()
            return ArtistSection(
                title = title?.text.orEmpty(),
                items = renderer.contents.mapNotNull {
                    it.musicTwoRowItemRenderer?.let(ArtistItemsPage::fromMusicTwoRowItemRenderer)
                        ?: it.musicResponsiveListItemRenderer?.let(ArtistItemsPage::fromMusicResponsiveListItemRenderer)
                },
                moreEndpoint = header?.moreContentButton?.buttonRenderer?.navigationEndpoint?.browseEndpoint
                    ?: header?.moreContentButton?.buttonRenderer?.command?.browseEndpoint
                    ?: title?.navigationEndpoint?.browseEndpoint
            )
        }
    }
}
