/*
 * ArchiveTune (2026)
 * © Chartreux Westia — github.com/ianshulyadav
 * GPL-3.0 License | Contributors: see git history
 * Do not remove or alter this notice. - Per GPL-3.0 Section 4 & Section 5
 */





package unshoo.ianshulyadav.pixelmusic.innertube.pages

import unshoo.ianshulyadav.pixelmusic.innertube.models.Album
import unshoo.ianshulyadav.pixelmusic.innertube.models.Artist
import unshoo.ianshulyadav.pixelmusic.innertube.models.MusicResponsiveListItemRenderer
import unshoo.ianshulyadav.pixelmusic.innertube.models.PlaylistItem
import unshoo.ianshulyadav.pixelmusic.innertube.models.SongItem
import unshoo.ianshulyadav.pixelmusic.innertube.models.getContinuation
import unshoo.ianshulyadav.pixelmusic.innertube.models.getItems
import unshoo.ianshulyadav.pixelmusic.innertube.models.response.BrowseResponse
import unshoo.ianshulyadav.pixelmusic.innertube.models.oddElements
import unshoo.ianshulyadav.pixelmusic.innertube.utils.parseTime

data class PlaylistPage(
    val playlist: PlaylistItem,
    val songs: List<SongItem>,
    val songsContinuation: String?,
    val continuation: String?,
) {
    companion object {
        internal fun fromBrowseResponse(playlistId: String, response: BrowseResponse): PlaylistPage {
            val columns = response.contents?.twoColumnBrowseResultsRenderer
            val primary = columns?.tabs?.firstOrNull()?.tabRenderer?.content?.sectionListRenderer
                ?: response.contents?.singleColumnBrowseResultsRenderer?.tabs?.firstOrNull()
                    ?.tabRenderer?.content?.sectionListRenderer
                ?: response.contents?.sectionListRenderer
            val sections = primary?.contents.orEmpty()
            val editable = sections.firstNotNullOfOrNull { it.musicEditablePlaylistDetailHeaderRenderer }
                ?: response.header?.musicEditablePlaylistDetailHeaderRenderer
            val headers = listOfNotNull(editable?.header?.musicResponsiveHeaderRenderer,
                response.header?.musicResponsiveHeaderRenderer) + sections.mapNotNull { it.musicResponsiveHeaderRenderer }
            val detail = editable?.header?.musicDetailHeaderRenderer ?: response.header?.musicDetailHeaderRenderer
            val header = headers.firstOrNull()
            val title = headers.firstNotNullOfOrNull { it.title.runs?.firstOrNull()?.text }
                ?: detail?.title?.runs?.firstOrNull()?.text ?: error("PLAYLIST_PRIVATE")
            val thumbnail = headers.firstNotNullOfOrNull { it.thumbnail?.getThumbnailUrl() }
                ?: detail?.thumbnail?.getThumbnailUrl()
                ?: editable?.thumbnail?.getThumbnailUrl()
                ?: response.microformat?.microformatDataRenderer?.thumbnail?.getThumbnailUrl()
            val subtitle = header?.secondSubtitle?.runs ?: detail?.secondSubtitle?.runs
            val menu = header?.buttons?.firstNotNullOfOrNull { it.menuRenderer }?.items.orEmpty()
            val description = detail?.description?.runs?.joinToString("") { it.text }
                ?: sections.firstNotNullOfOrNull {
                    it.musicDescriptionShelfRenderer?.description?.runs?.joinToString("") { run -> run.text }
                }

            // The location of the song shelf is independent of the artwork/header format.
            val list = columns?.secondaryContents?.sectionListRenderer ?: primary
            val shelf = list?.contents?.firstNotNullOfOrNull { it.musicPlaylistShelfRenderer }
            val musicShelf = list?.contents?.firstNotNullOfOrNull { it.musicShelfRenderer }
            val rows = shelf?.contents ?: musicShelf?.contents.orEmpty()
            return PlaylistPage(
                playlist = PlaylistItem(
                    id = playlistId,
                    title = title,
                    author = header?.straplineTextOne?.runs?.firstOrNull()?.let {
                        Artist(name = it.text, id = it.navigationEndpoint?.browseEndpoint?.browseId)
                    },
                    songCountText = PageHelper.extractPlaylistSongCountText(subtitle) ?: subtitle?.firstOrNull()?.text,
                    thumbnail = thumbnail,
                    description = description,
                    playEndpoint = header?.buttons?.firstOrNull()?.musicPlayButtonRenderer?.playNavigationEndpoint?.anyWatchEndpoint,
                    shuffleEndpoint = menu.firstOrNull()?.menuNavigationItemRenderer?.navigationEndpoint?.watchPlaylistEndpoint,
                    radioEndpoint = menu.find { it.menuNavigationItemRenderer?.icon?.iconType == "MIX" }
                        ?.menuNavigationItemRenderer?.navigationEndpoint?.watchPlaylistEndpoint,
                    isEditable = editable != null
                ),
                songs = rows.getItems().mapNotNull { fromMusicResponsiveListItemRenderer(it) },
                songsContinuation = rows.getContinuation() ?: shelf?.continuations?.getContinuation()
                    ?: musicShelf?.continuations?.getContinuation(),
                continuation = list?.continuations?.getContinuation()
            )
        }

        fun fromMusicResponsiveListItemRenderer(renderer: MusicResponsiveListItemRenderer): SongItem? {
            return SongItem(
                id = renderer.playlistItemData?.videoId ?: return null,
                title = renderer.flexColumns.firstOrNull()
                    ?.musicResponsiveListItemFlexColumnRenderer?.text
                    ?.runs?.firstOrNull()?.text ?: return null,
                artists = renderer.flexColumns.getOrNull(1)?.musicResponsiveListItemFlexColumnRenderer?.text?.runs?.oddElements()?.map {
                    Artist(
                        name = it.text,
                        id = it.navigationEndpoint?.browseEndpoint?.browseId,
                    )
                }.orEmpty(),
                album = PageHelper.extractAlbum(renderer),
                duration = renderer.fixedColumns?.firstOrNull()?.musicResponsiveListItemFlexColumnRenderer?.text?.runs?.firstOrNull()?.text?.parseTime(),
                thumbnail = renderer.thumbnail?.getThumbnailUrl() ?: return null,
                explicit = renderer.badges?.find {
                    it.musicInlineBadgeRenderer?.icon?.iconType == "MUSIC_EXPLICIT_BADGE"
                } != null,
                endpoint = renderer.overlay?.musicItemThumbnailOverlayRenderer?.content?.musicPlayButtonRenderer?.playNavigationEndpoint?.watchEndpoint,
                setVideoId = renderer.playlistItemData.playlistSetVideoId,
                likeStatus = renderer.likeStatus
            )
        }
    }
}
