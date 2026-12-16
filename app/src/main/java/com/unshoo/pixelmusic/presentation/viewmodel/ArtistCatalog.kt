package com.unshoo.pixelmusic.presentation.viewmodel

import com.unshoo.pixelmusic.data.remote.youtube.toNativeSong
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import unshoo.ianshulyadav.pixelmusic.innertube.YouTube
import unshoo.ianshulyadav.pixelmusic.innertube.models.AlbumItem
import unshoo.ianshulyadav.pixelmusic.innertube.models.AlbumReleaseType
import unshoo.ianshulyadav.pixelmusic.innertube.models.ArtistItem
import unshoo.ianshulyadav.pixelmusic.innertube.models.BrowseEndpoint
import unshoo.ianshulyadav.pixelmusic.innertube.models.PlaylistItem
import unshoo.ianshulyadav.pixelmusic.innertube.models.SongItem
import unshoo.ianshulyadav.pixelmusic.innertube.models.YTItem
import unshoo.ianshulyadav.pixelmusic.innertube.pages.ArtistItemsContinuationPage
import unshoo.ianshulyadav.pixelmusic.innertube.pages.ArtistItemsPage
import unshoo.ianshulyadav.pixelmusic.innertube.pages.ArtistSection

// Keep previews usable while each category loads. The same release can occur in
// Latest release, Albums, and a continuation. Only the browse ID identifies it.
private val singlesTitle = Regex("""(?i)\b(singles?|eps?|sencillos?|singoli|singulares?|синглы|сингли)\b""")
private val videoTitle = Regex("""(?i)\b(v[ií]deos?|clips?|видео)\b""")

internal fun ArtistDetailUiState.withCatalog(sections: List<ArtistSection>): ArtistDetailUiState {
    val releases = linkedMapOf<String, ArtistAlbumSection>()
    val tracks = linkedMapOf<String, SongItem>()
    val clips = linkedMapOf<String, SongItem>()
    val related = linkedMapOf<String, ArtistItem>()
    val featured = linkedMapOf<String, PlaylistItem>()
    for (section in sections) {
        val singles = singlesTitle.containsMatchIn(section.title)
        val videoShelf = videoTitle.containsMatchIn(section.title)
        for (item in section.items) {
            when (item) {
                is AlbumItem -> {
                    val isSingle = singles || item.releaseType != AlbumReleaseType.ALBUM
                    val previous = releases[item.browseId]
                    if (previous == null || isSingle && previous.sectionType != ArtistSectionType.SINGLE_EP) {
                        releases[item.browseId] = ArtistAlbumSection(
                            albumId = item.browseId.hashCode().toLong(),
                            title = item.title,
                            year = item.year ?: previous?.year,
                            albumArtUriString = item.thumbnail.ifBlank { previous?.albumArtUriString },
                            songs = emptyList(),
                            browseId = item.browseId,
                            sectionType = if (isSingle) ArtistSectionType.SINGLE_EP else ArtistSectionType.ALBUM
                        )
                    }
                }
                is SongItem -> {
                    if (videoShelf || !section.isTrackList && item.isMusicVideo) clips.putIfAbsent(item.id, item)
                    else tracks.putIfAbsent(item.id, item)
                }
                is ArtistItem -> if (item.id != browseId) related.putIfAbsent(item.id, item)
                is PlaylistItem -> featured.putIfAbsent(item.id, item)
            }
        }
    }
    val (albums, singles) = releases.values.partition { it.sectionType == ArtistSectionType.ALBUM }
    val latest = releases.values.maxByOrNull { it.year ?: 0 }
    val popular = tracks.values.map { it.toNativeSong() }
    return copy(
        songs = popular.ifEmpty { songs },
        popularSongs = popular,
        albumSections = albums,
        singlesAndEPs = singles,
        latestRelease = latest,
        latestReleaseType = latest?.let { if (it.sectionType == ArtistSectionType.ALBUM) "album" else "single" },
        videos = clips.values.map { it.toNativeSong() },
        relatedArtists = related.values.toList(),
        playlists = featured.values.toList()
    )
}

/** Follow a category to completion. Stop if the service sends the same cursor twice. */
internal suspend fun expandArtistCategory(
    endpoint: BrowseEndpoint?,
    initialCursor: String? = null,
    first: suspend (BrowseEndpoint) -> Result<ArtistItemsPage> = YouTube::artistItems,
    next: suspend (String) -> Result<ArtistItemsContinuationPage> = YouTube::artistItemsContinuation,
    onPage: (List<YTItem>) -> Unit
) {
    var cursor = initialCursor
    if (endpoint != null) {
        val page = first(endpoint).getOrThrow()
        currentCoroutineContext().ensureActive()
        onPage(page.items)
        cursor = page.continuation
    }
    val seen = mutableSetOf<String>()
    while (!cursor.isNullOrBlank() && seen.add(cursor)) {
        val continuation = next(cursor).getOrThrow()
        currentCoroutineContext().ensureActive()
        onPage(continuation.items)
        cursor = continuation.continuation
    }
}
