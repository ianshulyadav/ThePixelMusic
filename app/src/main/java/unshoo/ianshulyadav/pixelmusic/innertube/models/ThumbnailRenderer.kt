/*
 * ArchiveTune (2026)
 * © Chartreux Westia — github.com/ianshulyadav
 * GPL-3.0 License | Contributors: see git history
 * Do not remove or alter this notice. - Per GPL-3.0 Section 4 & Section 5
 */





package unshoo.ianshulyadav.pixelmusic.innertube.models

import kotlinx.serialization.Serializable

@Serializable
data class ThumbnailRenderer(
    val thumbnails: List<Thumbnail> = emptyList(),
    val musicThumbnailRenderer: MusicThumbnailRenderer? = null,
    val musicAnimatedThumbnailRenderer: MusicAnimatedThumbnailRenderer? = null,
    val croppedSquareThumbnailRenderer: MusicThumbnailRenderer? = null,
) {
    fun getThumbnailUrl(): String? =
        musicThumbnailRenderer?.getThumbnailUrl()
            ?: croppedSquareThumbnailRenderer?.getThumbnailUrl()
            ?: musicAnimatedThumbnailRenderer?.backupRenderer?.getThumbnailUrl()
            ?: musicAnimatedThumbnailRenderer?.animatedThumbnail?.thumbnails?.bestUrl()
            ?: thumbnails.bestUrl()

    @Serializable
    data class MusicThumbnailRenderer(
        val thumbnail: Thumbnails = Thumbnails(),
        val thumbnailCrop: String? = null,
        val thumbnailScale: String? = null,
    ) {
        fun getThumbnailUrl() = thumbnail.thumbnails.bestUrl()
    }

    @Serializable
    data class MusicAnimatedThumbnailRenderer(
        val animatedThumbnail: Thumbnails = Thumbnails(),
        val backupRenderer: MusicThumbnailRenderer = MusicThumbnailRenderer(),
    )
}

private fun List<Thumbnail>.bestUrl(): String? =
    asReversed().filter { it.url.isNotBlank() }.maxByOrNull { it.width ?: 0 }?.normalizedUrl
