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
import unshoo.ianshulyadav.pixelmusic.innertube.models.MusicTwoRowItemRenderer
import unshoo.ianshulyadav.pixelmusic.innertube.models.oddElements
import unshoo.ianshulyadav.pixelmusic.innertube.models.splitBySeparator

object NewReleaseAlbumPage {
    fun fromMusicTwoRowItemRenderer(renderer: MusicTwoRowItemRenderer): AlbumItem? {
        val endpoint = renderer.navigationEndpoint.browseEndpoint ?: return null
        if (!endpoint.isAlbumEndpoint && !endpoint.browseId.startsWith("FEmusic_album")) return null
        val subtitleRuns = renderer.subtitle?.runs ?: return null
        val subtitleGroups = subtitleRuns.splitBySeparator()

        val firstGroupText = subtitleGroups.firstOrNull()?.joinToString(separator = "") { it.text }?.trim()?.lowercase()
        val hasTypePrefix = firstGroupText == "album" || firstGroupText == "single" || firstGroupText == "ep" || 
                firstGroupText == "albums" || firstGroupText == "singles" || firstGroupText == "eps"

        val artistGroup = if (hasTypePrefix) {
            subtitleGroups.getOrNull(1)
        } else {
            subtitleGroups.firstOrNull()
        }

        val parsedArtists = artistGroup?.oddElements()?.map {
            Artist(
                name = it.text,
                id = it.navigationEndpoint?.browseEndpoint?.browseId,
            )
        } ?: return null

        return AlbumItem(
            browseId = endpoint.browseId,
            playlistId =
                renderer.thumbnailOverlay
                    ?.musicItemThumbnailOverlayRenderer
                    ?.content
                    ?.musicPlayButtonRenderer
                    ?.playNavigationEndpoint
                    ?.watchPlaylistEndpoint
                    ?.playlistId.orEmpty(),
            title =
                renderer.title.runs
                    ?.firstOrNull()
                    ?.text ?: return null,
            artists = parsedArtists,
            year =
                subtitleRuns
                    .lastOrNull()
                    ?.text
                    ?.toIntOrNull(),
            releaseType = AlbumReleaseType.fromLabel(
                if (hasTypePrefix) {
                    subtitleGroups.firstOrNull()?.joinToString(separator = "") { it.text }
                } else {
                    null
                }
            ),
            thumbnail = renderer.thumbnailRenderer.musicThumbnailRenderer?.getThumbnailUrl() ?: return null,
            explicit =
                renderer.subtitleBadges?.find {
                    it.musicInlineBadgeRenderer?.icon?.iconType == "MUSIC_EXPLICIT_BADGE"
                } != null,
        )
    }
}
