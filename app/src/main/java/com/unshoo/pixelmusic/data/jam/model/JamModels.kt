package com.unshoo.pixelmusic.data.jam.model

import androidx.annotation.Keep
import com.unshoo.pixelmusic.data.model.Song
import com.unshoo.pixelmusic.data.remote.youtube.toNativeSong

@Keep
data class JamPlaybackState(
    var trackId: String = "",
    var title: String = "",
    var artist: String = "",
    var artworkUrl: String = "",
    var source: String = "YOUTUBE",
    var isPlaying: Boolean = false,
    var positionMs: Long = 0L,
    /** relay server-time domain: host wall clock + host's relay server-time offset at capture. */
    var serverTimestamp: Long = 0L,
    /** Host's raw wall clock at capture. LAN guests pair this with their LAN clock offset. */
    var hostClockMs: Long = 0L,
    var durationMs: Long = 0L,
    var youtubeId: String? = null,
    var contentUri: String? = null,
    var updatedBy: String? = null
)

@Keep
data class JamParticipant(
    var userId: String = "",
    var name: String = "",
    var isHost: Boolean = false,
    var isPending: Boolean = false,
    var joinedAt: Long = 0L,
    var device: String = ""
)

@Keep
data class JamQueueItem(
    var queueId: String = "",
    var trackId: String = "",
    var title: String = "",
    var artist: String = "",
    var artworkUrl: String = "",
    var source: String = "YOUTUBE",
    var durationMs: Long = 0L,
    var youtubeId: String? = null,
    var contentUri: String? = null,
    var addedBy: String = "",
    var addedByName: String = "",
    var addedAt: Long = 0L,
    var isPlayNext: Boolean = false
)

@Keep
data class JamRoomSettings(
    var allowGuestsToAddTracks: Boolean = true,
    var allowGuestsToControlPlayback: Boolean = true,
    var requireHostApprovalToJoin: Boolean = false
)

@Keep
data class JamActivityLogItem(
    var id: String = "",
    var iconType: String = "info", // "play", "pause", "skip", "join", "leave", "queue"
    var message: String = "",
    var timestamp: Long = System.currentTimeMillis()
)

/**
 * Explicit source classification for Jam. Replaces the old "any 11-character id is a YouTube
 * video" guess, which misfiled e.g. `saavn_abcde` and numeric MediaStore ids.
 */
object JamTrackSource {
    const val YOUTUBE = "YOUTUBE"
    const val JIOSAAVN = "JIOSAAVN"
    const val LOCAL = "LOCAL"

    fun youtubeIdOf(id: String, contentUri: String?, explicitYoutubeId: String?): String? =
        explicitYoutubeId?.takeIf { it.isNotBlank() }
            ?: contentUri?.takeIf { it.startsWith("youtube:") }
                ?.removePrefix("youtube://")?.removePrefix("youtube:")?.substringBefore('?')
                ?.takeIf { it.isNotBlank() }
            ?: id.takeIf { it.startsWith("youtube_") }?.removePrefix("youtube_")?.takeIf { it.isNotBlank() }

    fun classify(id: String, contentUri: String?, explicitYoutubeId: String?): String = when {
        youtubeIdOf(id, contentUri, explicitYoutubeId) != null -> YOUTUBE
        id.startsWith("saavn_") ||
            contentUri?.startsWith("saavn:") == true ||
            contentUri?.contains("saavncdn.com") == true -> JIOSAAVN
        else -> LOCAL
    }
}

fun Song.toJamQueueItem(
    addedBy: String = "",
    addedByName: String = "",
    isPlayNext: Boolean = false
): JamQueueItem {
    val ytId = JamTrackSource.youtubeIdOf(id, contentUriString, youtubeId)
    val src = JamTrackSource.classify(id, contentUriString, youtubeId)

    return JamQueueItem(
        queueId = id,
        trackId = id,
        title = title,
        artist = artist,
        artworkUrl = albumArtUriString ?: "",
        source = src,
        durationMs = duration,
        youtubeId = ytId,
        contentUri = contentUriString,
        addedBy = addedBy,
        addedByName = addedByName,
        addedAt = System.currentTimeMillis(),
        isPlayNext = isPlayNext
    )
}

fun JamQueueItem.toNativeSong(): Song = toSong()

fun JamQueueItem.toSong(): Song {
    val ytId = JamTrackSource.youtubeIdOf(trackId, contentUri, youtubeId)

    if (ytId != null) {
        return com.unshoo.pixelmusic.data.model.youtube.Song(
            youtubeId = ytId,
            title = title,
            artist = artist,
            thumbnailHref = artworkUrl.ifBlank { "https://i.ytimg.com/vi/$ytId/hqdefault.jpg" }
        ).toNativeSong()
    }

    // No YouTube id: play the host's URI (JioSaavn streams). Never invent a youtube:// URI for
    // a local file, which could never resolve.
    val uri = contentUri.orEmpty()

    return Song(
        id = trackId.ifBlank { queueId },
        title = title,
        artist = artist,
        artistId = 0L,
        artists = emptyList(),
        album = "Jam Queue",
        albumId = 0L,
        albumArtist = artist,
        path = "",
        contentUriString = uri,
        albumArtUriString = artworkUrl.takeIf { it.isNotBlank() },
        duration = durationMs,
        genre = "Jam",
        lyrics = null,
        isFavorite = false,
        trackNumber = 0,
        discNumber = null,
        year = 0,
        dateAdded = addedAt,
        dateModified = addedAt,
        mimeType = "audio/*",
        bitrate = null,
        sampleRate = null,
        youtubeId = ytId
    )
}

@Keep
data class JamRoom(
    var roomId: String = "",
    var hostId: String = "",
    var hostName: String = "",
    var createdAt: Long = 0L,
    var playback: JamPlaybackState? = null,
    var participants: Map<String, JamParticipant> = emptyMap(),
    var hostQueueList: List<JamQueueItem> = emptyList(),
    var currentIndex: Int = 0,
    var repeatMode: Int = 0,
    var shuffleEnabled: Boolean = false,
    var settings: JamRoomSettings = JamRoomSettings(),
    var activityLog: List<JamActivityLogItem> = emptyList(),
    var localHostIp: String? = null,
    var localPort: Int? = null,
    /** True for online (relay) rooms; false for Wi-Fi-only rooms. */
    var isOnline: Boolean = false
)

enum class JamRole {
    NONE,
    HOST,
    GUEST
}

enum class JamAudioOutputMode {
    THIS_DEVICE,  // Sync & stream audio directly on this device
    HOST_DEVICE   // Listen on host's device in room; use this phone as remote control
}

sealed interface JamControlAction {
    data object Play : JamControlAction
    data object Pause : JamControlAction
    data object SkipNext : JamControlAction
    data object SkipPrevious : JamControlAction
    data class SeekTo(val positionMs: Long) : JamControlAction
    data class SeekToIndex(val index: Int, val positionMs: Long = 0L) : JamControlAction
    data class SeekToTrack(val trackId: String, val positionMs: Long = 0L) : JamControlAction
    data class SetShuffle(val enabled: Boolean) : JamControlAction
    data class SetRepeatMode(val repeatMode: Int) : JamControlAction
    /** Move [trackId] to where [anchorTrackId] is now (queue drag); ids, not indices, so it lands right on every phone. */
    data class MoveTrack(val trackId: String, val anchorTrackId: String) : JamControlAction
    data class RemoveTrack(val trackId: String) : JamControlAction
    /** [playNow]: a guest tapped the song to play it (e.g. from Search): insert next and jump to it. */
    data class AddTrack(
        val track: JamQueueItem,
        val isPlayNext: Boolean,
        val playNow: Boolean = false
    ) : JamControlAction
}
