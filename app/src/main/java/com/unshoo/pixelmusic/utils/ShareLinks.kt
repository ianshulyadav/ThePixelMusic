package com.unshoo.pixelmusic.utils

import com.unshoo.pixelmusic.data.model.Song

/**
 * Links PixelMusic hands out when sharing a song.
 *
 * Online songs share `https://www.pixelmusic.me/listen?v=<id>` instead of a YouTube URL:
 * Android opens it straight in PixelMusic when installed (verified App Link, see
 * MainActivity "/listen"), and the website shows a "Get PixelMusic" page otherwise.
 * Songs that only exist on this phone can't be opened elsewhere, so they share the site.
 */
object ShareLinks {
    const val SITE = "https://www.pixelmusic.me"

    private val YT_ID = Regex("^[A-Za-z0-9_-]{11}$")

    fun forYoutubeId(videoId: String): String = "$SITE/listen?v=$videoId"

    // Only trust provider metadata and explicit YouTube identifiers, never a bare local ID.
    internal fun musicUrl(youtubeId: String?, songId: String, uri: String): String? {
        val id = sequenceOf(youtubeId, songId.takeIf { it.startsWith("youtube_") },
            uri.takeIf { it.startsWith("youtube://") })
            .filterNotNull()
            .map { YouTubeIdUtils.extractVideoId(it.trim()) }
            .firstOrNull { YT_ID.matches(it) } ?: return null
        return "https://music.youtube.com/watch?v=$id"
    }

    fun forSong(song: Song): String =
        song.youtubeId?.takeIf { YT_ID.matches(it) }?.let(::forYoutubeId) ?: "$SITE/"

    fun isShareable(song: Song): Boolean = song.youtubeId?.let { YT_ID.matches(it) } == true
}
