package com.unshoo.pixelmusic.data.model

import kotlinx.serialization.Serializable

@Serializable
data class QueueItem(
    val id: Long, // ID único de la canción
    val albumArtUri: String? = null
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (javaClass != other?.javaClass) return false

        other as QueueItem

        if (id != other.id) return false
        if (albumArtUri != other.albumArtUri) return false

        return true
    }

    override fun hashCode(): Int {
        var result = id.hashCode()
        result = 31 * result + (albumArtUri?.hashCode() ?: 0)
        return result
    }
}

@Serializable
data class WidgetThemeColors(
    val lightSurfaceContainer: Int,
    val lightSurfaceContainerLowest: Int = 0,
    val lightSurfaceContainerLow: Int = 0,
    val lightSurfaceContainerHigh: Int = 0,
    val lightSurfaceContainerHighest: Int = 0,
    val lightTitle: Int,
    val lightArtist: Int,
    val lightPlayPauseBackground: Int,
    val lightPlayPauseIcon: Int,
    val lightPrevNextBackground: Int,
    val lightPrevNextIcon: Int,

    val darkSurfaceContainer: Int,
    val darkSurfaceContainerLowest: Int = 0,
    val darkSurfaceContainerLow: Int = 0,
    val darkSurfaceContainerHigh: Int = 0,
    val darkSurfaceContainerHighest: Int = 0,
    val darkTitle: Int,
    val darkArtist: Int,
    val darkPlayPauseBackground: Int,
    val darkPlayPauseIcon: Int,
    val darkPrevNextBackground: Int,
    val darkPrevNextIcon: Int,

    // Optional expressive slots for artwork/theme-adaptive widget controls (defaults keep old snapshots valid)
    val lightTertiaryFixedDim: Int = 0,
    val lightOnTertiaryFixed: Int = 0,
    val lightSecondaryFixedDim: Int = 0,
    val lightOnSecondaryFixed: Int = 0,
    val lightPrimaryFixedDim: Int = 0,
    val lightOnPrimaryFixed: Int = 0,
    val lightPrimaryContainer: Int = 0,
    val lightOnPrimaryContainer: Int = 0,
    val lightSecondaryContainer: Int = 0,
    val lightOnSecondaryContainer: Int = 0,
    val lightPrimary: Int = 0,

    val darkTertiaryFixedDim: Int = 0,
    val darkOnTertiaryFixed: Int = 0,
    val darkSecondaryFixedDim: Int = 0,
    val darkOnSecondaryFixed: Int = 0,
    val darkPrimaryFixedDim: Int = 0,
    val darkOnPrimaryFixed: Int = 0,
    val darkPrimaryContainer: Int = 0,
    val darkOnPrimaryContainer: Int = 0,
    val darkSecondaryContainer: Int = 0,
    val darkOnSecondaryContainer: Int = 0,
    val darkPrimary: Int = 0,
) {
    companion object
}

@Serializable
data class PlayerInfo(
    val songTitle: String = "",
    val artistName: String = "",
    val isPlaying: Boolean = false,
    val albumArtUri: String? = null,
    val albumArtBitmapData: ByteArray? = null,
    val currentPositionMs: Long = 0L,
    val totalDurationMs: Long = 0L,
    val isFavorite: Boolean = false,
    val lyrics: Lyrics? = null,
    val isLoadingLyrics: Boolean = false,
    val queue: List<QueueItem> = emptyList(),
    val themeColors: WidgetThemeColors? = null,
    val appThemeColors: WidgetThemeColors? = null,
    val isDarkTheme: Boolean = true,
    val outputDeviceName: String = "",
    val outputDeviceType: Int = 0, // 0 = Phone, 1 = Bluetooth, 2 = Headphones/USB
    val prevArtUri: String? = null,
    val nextArtUri: String? = null,
    val isShuffleEnabled: Boolean = false,
    val repeatMode: Int = 0, // 0 = OFF, 1 = ONE, 2 = ALL
) {
    // equals y hashCode para ByteArray, ya que el por defecto no es comparando contenido
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (javaClass != other?.javaClass) return false

        other as PlayerInfo

        if (songTitle != other.songTitle) return false
        if (artistName != other.artistName) return false
        if (isPlaying != other.isPlaying) return false
        if (albumArtUri != other.albumArtUri) return false
        if (!albumArtBitmapData.contentEquals(other.albumArtBitmapData)) return false
        if (currentPositionMs != other.currentPositionMs) return false
        if (totalDurationMs != other.totalDurationMs) return false
        if (isFavorite != other.isFavorite) return false
        if (queue != other.queue) return false
        if (lyrics != other.lyrics) return false
        if (isLoadingLyrics != other.isLoadingLyrics) return false
        if (themeColors != other.themeColors) return false
        if (appThemeColors != other.appThemeColors) return false
        if (isDarkTheme != other.isDarkTheme) return false
        if (outputDeviceName != other.outputDeviceName) return false
        if (outputDeviceType != other.outputDeviceType) return false
        if (prevArtUri != other.prevArtUri) return false
        if (nextArtUri != other.nextArtUri) return false
        if (isShuffleEnabled != other.isShuffleEnabled) return false
        if (repeatMode != other.repeatMode) return false

        return true
    }

    override fun hashCode(): Int {
        var result = songTitle.hashCode()
        result = 31 * result + artistName.hashCode()
        result = 31 * result + isPlaying.hashCode()
        result = 31 * result + (albumArtUri?.hashCode() ?: 0)
        result = 31 * result + artworkPayloadHash(albumArtBitmapData)
        result = 31 * result + currentPositionMs.hashCode()
        result = 31 * result + totalDurationMs.hashCode()
        result = 31 * result + isFavorite.hashCode()
        result = 31 * result + queue.hashCode()
        result = 31 * result + (lyrics?.hashCode() ?: 0)
        result = 31 * result + isLoadingLyrics.hashCode()
        result = 31 * result + (themeColors?.hashCode() ?: 0)
        result = 31 * result + (appThemeColors?.hashCode() ?: 0)
        result = 31 * result + isDarkTheme.hashCode()
        result = 31 * result + outputDeviceName.hashCode()
        result = 31 * result + outputDeviceType
        result = 31 * result + (prevArtUri?.hashCode() ?: 0)
        result = 31 * result + (nextArtUri?.hashCode() ?: 0)
        result = 31 * result + isShuffleEnabled.hashCode()
        result = 31 * result + repeatMode
        return result
    }
}

private fun artworkPayloadHash(bytes: ByteArray?): Int {
    if (bytes == null) return 0
    if (bytes.isEmpty()) return 1
    // Avoid ByteArray.contentHashCode() on every hashCode call; artwork can be large and
    // hashCode may be invoked from Compose/Glance diffing.
    return 31 * bytes.size + 17 * bytes.first().toInt() + bytes.last().toInt()
}
