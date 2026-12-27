package com.unshoo.pixelmusic.presentation.components

import android.content.Context
import com.unshoo.pixelmusic.data.database.youtube.AppDatabase
import com.unshoo.pixelmusic.presentation.viewmodel.AlbumIdMapper
import com.unshoo.pixelmusic.presentation.viewmodel.SearchStateHolder
import com.unshoo.pixelmusic.data.model.Artist
import com.unshoo.pixelmusic.data.model.Song
import com.unshoo.pixelmusic.data.remote.youtube.SongDataSource
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

private fun String?.routeId() = this?.trim()?.takeUnless {
    it.isEmpty() || it == "0" || it == "-1" || it.equals("null", ignoreCase = true)
}

internal fun Song.playerArtistRoute(artist: Artist? = null): String? {
    val ref = if (artist == null) primaryArtist else artists.firstOrNull {
        it.name.trim().equals(artist.name.trim(), ignoreCase = true)
    }
    val id = artist?.id ?: primaryArtist.id
    val name = (artist?.name ?: primaryArtist.name).trim()
    return artist?.channelId.routeId() ?: ref?.channelId.routeId()
        ?: id.takeIf { it > 0 && !isYouTube }?.toString()
        ?: name.takeIf { it.isNotEmpty() }
        ?: id.toString().routeId()
}

internal suspend fun Song.playerAlbumRoute(context: Context): String? = playerAlbumRoute { videoId ->
    val app = context.applicationContext
    val mapped = if (albumId != 0L && albumId != -1L) {
        SearchStateHolder.albumIdMap[albumId] ?: AlbumIdMapper.getBrowseId(app, albumId)
    } else null
    mapped.routeId()
        ?: AppDatabase.getInstance(app).songRepository().getSong(videoId)?.albumBrowseId.routeId()
        ?: SongDataSource().getSongInfo(videoId).albumBrowseId
}

// Online song rows can carry a negative hash of the album title. It is not a browse ID.
internal suspend fun Song.playerAlbumRoute(
    lookup: suspend (String) -> String?,
): String? {
    albumBrowseId.routeId()?.let { return it }
    val videoId = youtubeId.routeId()
        ?: contentUriString.takeIf { it.startsWith("youtube://") }?.removePrefix("youtube://").routeId()
        ?: id.takeIf { it.startsWith("youtube_") }?.removePrefix("youtube_").routeId()
    if (videoId != null) {
        val browseId = try {
            withTimeoutOrNull(4500) { withContext(Dispatchers.IO) { lookup(videoId) } }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            null
        }
        browseId.routeId()?.let { return it }
        if (albumId < 0L) return null
    }
    return albumId.toString().routeId()
}
