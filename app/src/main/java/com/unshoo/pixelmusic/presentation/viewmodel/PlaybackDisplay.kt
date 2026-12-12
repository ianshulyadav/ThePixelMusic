package com.unshoo.pixelmusic.presentation.viewmodel

import com.unshoo.pixelmusic.data.model.Song

internal fun isPendingPlaybackMismatch(preparingId: String?, reportedId: String?): Boolean =
    preparingId != null && reportedId?.removePrefix("song:") != preparingId.removePrefix("song:")

// The library row can arrive before its metadata. Keep the search result visible
// while accepting playback information (duration, favorite status, etc.) from it.
internal fun Song.withDisplayedMetadata(displayed: Song?): Song {
    if (displayed == null || displayed.id != id || !id.startsWith("youtube_")) return this
    val keepArtist = artist.isBlank() || artist.equals("Unknown Artist", ignoreCase = true)
    return copy(
        title = title.takeUnless { it.isBlank() || it.equals("Unknown Title", ignoreCase = true) } ?: displayed.title,
        artist = if (keepArtist) displayed.artist else artist,
        artists = if (keepArtist || (artists.isEmpty() && artist == displayed.artist)) displayed.artists else artists,
        albumArtUriString = displayed.albumArtUriString?.takeIf { it.isNotBlank() } ?: albumArtUriString,
        duration = duration.takeIf { it > 0 } ?: displayed.duration
    )
}
