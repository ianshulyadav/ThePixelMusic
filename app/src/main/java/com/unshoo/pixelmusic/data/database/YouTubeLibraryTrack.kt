package com.unshoo.pixelmusic.data.database

import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * Current YouTube playlist and download eligibility for the Songs tab. The source tables
 * live in a separate Room database, so the paging query needs an indexed local copy.
 * A row with downloaded = false belongs to a regular saved playlist.
 */
@Entity(tableName = "youtube_library_tracks")
data class YouTubeLibraryTrack(
    @PrimaryKey val uri: String,
    val downloaded: Boolean,
    @androidx.room.ColumnInfo(name = "download_path") val downloadPath: String? = null,
)
