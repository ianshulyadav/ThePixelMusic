/*
 * ArchiveTune (2026)
 * © Chartreux Westia — github.com/ianshulyadav
 * GPL-3.0 License | Contributors: see git history
 * Do not remove or alter this notice. - Per GPL-3.0 Section 4 & Section 5
 */





package unshoo.ianshulyadav.pixelmusic.innertube.pages

import unshoo.ianshulyadav.pixelmusic.innertube.models.AlbumItem
import unshoo.ianshulyadav.pixelmusic.innertube.models.AlbumReleaseType
import unshoo.ianshulyadav.pixelmusic.innertube.models.Artist
import unshoo.ianshulyadav.pixelmusic.innertube.models.ArtistItem
import unshoo.ianshulyadav.pixelmusic.innertube.models.MusicResponsiveListItemRenderer
import unshoo.ianshulyadav.pixelmusic.innertube.models.MusicTwoRowItemRenderer
import unshoo.ianshulyadav.pixelmusic.innertube.models.PlaylistItem
import unshoo.ianshulyadav.pixelmusic.innertube.models.SongItem
import unshoo.ianshulyadav.pixelmusic.innertube.models.YTItem
import unshoo.ianshulyadav.pixelmusic.innertube.models.oddElements
import unshoo.ianshulyadav.pixelmusic.innertube.models.splitBySeparator
import unshoo.ianshulyadav.pixelmusic.innertube.search.SearchItemParser
import unshoo.ianshulyadav.pixelmusic.innertube.utils.parseTime

data class ArtistItemsPage(
    val title: String,
    val items: List<YTItem>,
    val continuation: String?,
) {
    companion object {
        fun fromMusicResponsiveListItemRenderer(renderer: MusicResponsiveListItemRenderer): YTItem? =
            SearchItemParser.toYTItem(renderer)?.let { item ->
                if (item is SongItem) item.copy(
                    duration = item.duration ?: renderer.fixedColumns?.firstOrNull()
                        ?.musicResponsiveListItemFlexColumnRenderer?.text?.runs?.firstOrNull()?.text?.parseTime()
                ) else item
            }

        // Use the same decoder for the preview, the full grid and every continuation.
        // A browse ID is enough to open a release even if the play overlay is absent.
        fun fromMusicTwoRowItemRenderer(renderer: MusicTwoRowItemRenderer): YTItem? {
            val titleRun = renderer.title.runs?.firstOrNull() ?: return null
            val browse = renderer.navigationEndpoint.browseEndpoint ?: titleRun.navigationEndpoint?.browseEndpoint
            val id = browse?.browseId?.takeIf { it.isNotBlank() }
            val watch = renderer.navigationEndpoint.anyWatchEndpoint ?: titleRun.navigationEndpoint?.anyWatchEndpoint
            val play = renderer.thumbnailOverlay?.musicItemThumbnailOverlayRenderer?.content
                ?.musicPlayButtonRenderer?.playNavigationEndpoint?.anyWatchEndpoint
            val subtitle = renderer.subtitle?.runs.orEmpty()
            val thumbnail = renderer.thumbnailRenderer.getThumbnailUrl()
            val explicit = renderer.subtitleBadges?.any {
                it.musicInlineBadgeRenderer?.icon?.iconType == "MUSIC_EXPLICIT_BADGE"
            } == true
            val menu = renderer.menu?.menuRenderer?.items.orEmpty()
            fun menuEndpoint(icon: String) = menu.firstOrNull {
                it.menuNavigationItemRenderer?.icon?.iconType == icon
            }?.menuNavigationItemRenderer?.navigationEndpoint?.anyWatchEndpoint

            return when {
                id != null && (browse.isAlbumEndpoint || id.startsWith("FEmusic_album")) -> AlbumItem(
                    browseId = id,
                    playlistId = play?.playlistId ?: watch?.playlistId ?: id,
                    title = titleRun.text,
                    artists = null,
                    year = subtitle.firstNotNullOfOrNull { it.text.trim().toIntOrNull()?.takeIf { y -> y in 1000..9999 } },
                    thumbnail = thumbnail.orEmpty(),
                    explicit = explicit,
                    releaseType = AlbumReleaseType.fromLabel(subtitle.firstOrNull()?.text)
                )
                id != null && browse.isArtistEndpoint -> ArtistItem(
                    id = id,
                    title = titleRun.text,
                    thumbnail = thumbnail,
                    channelId = menu.firstNotNullOfOrNull {
                        it.toggleMenuServiceItemRenderer?.defaultServiceEndpoint?.subscribeEndpoint?.channelIds?.firstOrNull()
                    } ?: id,
                    shuffleEndpoint = menuEndpoint("MUSIC_SHUFFLE"),
                    radioEndpoint = menuEndpoint("MIX"),
                    monthlyListenerCountText = subtitle.joinToString("") { it.text }.ifBlank { null }
                )
                id != null && browse.isPlaylistEndpoint -> PlaylistItem(
                    id = id.removePrefix("VL"),
                    title = titleRun.text,
                    author = subtitle.firstOrNull()?.let { Artist(it.text, it.navigationEndpoint?.browseEndpoint?.browseId) },
                    songCountText = subtitle.lastOrNull()?.text,
                    thumbnail = thumbnail,
                    playEndpoint = play,
                    shuffleEndpoint = menuEndpoint("MUSIC_SHUFFLE"),
                    radioEndpoint = menuEndpoint("MIX")
                )
                else -> {
                    val endpoint = watch ?: play ?: return null
                    SongItem(
                        id = endpoint.videoId?.takeIf { it.isNotBlank() } ?: return null,
                        title = titleRun.text,
                        artists = subtitle.splitBySeparator().firstOrNull().orEmpty().oddElements().map {
                            Artist(it.text, it.navigationEndpoint?.browseEndpoint?.browseId)
                        },
                        album = PageHelper.extractAlbum(renderer),
                        thumbnail = thumbnail.orEmpty(),
                        explicit = explicit,
                        endpoint = endpoint
                    )
                }
            }
        }
    }
}
