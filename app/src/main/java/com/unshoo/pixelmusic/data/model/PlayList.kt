package com.unshoo.pixelmusic.data.model

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.Stable
import kotlinx.serialization.Serializable

@Immutable
@Serializable
data class Playlist(
    val id: String,
    val name: String,
    val songIds: List<String>,
    val createdAt: Long = System.currentTimeMillis(),
    val lastModified: Long = System.currentTimeMillis(),
    val isAiGenerated: Boolean = false,
    val isQueueGenerated: Boolean = false,
    val coverImageUri: String? = null,
    val coverColorArgb: Int? = null,
    val coverIconName: String? = null,
    val coverShapeType: String? = null, // "Circle", "SmoothRect", etc. Storing as String to avoid Enum import issues if moved
    val coverShapeDetail1: Float? = null, // e.g., CornerRadius / StarCurve
    val coverShapeDetail2: Float? = null, // e.g., Smoothness / StarRotation
    val coverShapeDetail3: Float? = null, // e.g., StarScale
    val coverShapeDetail4: Float? = null, // e.g., Star Sides (Int)
    val source: String = "LOCAL", // Source: "LOCAL", "NETEASE", "TELEGRAM", "AI", etc.
    val isPinned: Boolean = false,
    // Optional remote/library count shown before a full playlist hydration finishes.
    // Keeps YouTube Music playlists from displaying "0 Song" while details load.
    val displaySongCount: Int? = null,
    @kotlinx.serialization.Transient val coverRevision: Long = 0L,
    @kotlinx.serialization.Transient val offlineCoverPath: String? = null
) {
    val isYouTubeMusicPlaylist: Boolean
        get() = (source.equals("YOUTUBE", ignoreCase = true) || source.equals("YOUTUBE_MUSIC", ignoreCase = true)) &&
            !id.startsWith("yt_import_") && id != "mixed_for_you_all" && id != "_downloaded_"
}

enum class PlaylistShapeType {
    Circle,
    SmoothRect,
    RotatedPill,
    Star
}
