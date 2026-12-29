package com.unshoo.pixelmusic.data.spotify

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import com.unshoo.pixelmusic.data.model.Playlist

@Serializable
data class SpotifyClientTokenRequest(
    @SerialName("client_data") val clientData: ClientData,
) {
    @Serializable
    data class ClientData(
        @SerialName("client_version") val clientVersion: String,
        @SerialName("client_id") val clientId: String,
        @SerialName("js_sdk_data") val jsSdkData: JsSdkData,
    ) {
        @Serializable
        data class JsSdkData(
            @SerialName("device_brand") val deviceBrand: String = "unknown",
            @SerialName("device_model") val deviceModel: String = "unknown",
            @SerialName("os") val os: String = "android",
            @SerialName("os_version") val osVersion: String = "unknown",
            @SerialName("device_id") val deviceId: String = "",
            @SerialName("device_type") val deviceType: String = "computer",
        )
    }
}

@Serializable
data class SpotifyClientTokenResponse(
    @SerialName("response_type") val responseType: String? = null,
    @SerialName("granted_token") val grantedToken: GrantedToken? = null,
) {
    @Serializable
    data class GrantedToken(
        @SerialName("token") val token: String? = null,
        @SerialName("expires_after_seconds") val expiresAfterSeconds: Long? = null,
        @SerialName("refresh_after_seconds") val refreshAfterSeconds: Long? = null,
    )
}

@Serializable
data class SpotifyPersonalTokenResponse(
    @SerialName("clientId") val clientId: String? = null,
    @SerialName("accessToken") val accessToken: String? = null,
    @SerialName("accessTokenExpirationTimestampMs") val accessTokenExpirationTimestampMs: Long? = null,
    @SerialName("isAnonymous") val isAnonymous: Boolean? = null,
)

@Serializable
data class SpotifyServerTimeResponse(
    @SerialName("serverTime") val serverTime: Long? = null,
)

@Serializable
data class SpotifyUserPlaylistSummary(
    val id: String,
    val name: String,
    val owner: String = "",
    val coverUrl: String? = null,
    val trackCount: Int? = null,
    val description: String? = null,
)

// Keep unvisited Spotify rows in memory. A saved playlist owns its local edits and
// playable membership, while Spotify supplies the count before hydration.
internal fun SpotifyUserPlaylistSummary.asPlaylist(timestamp: Long = 0L) = Playlist(
    id = "spotify_$id", name = name, songIds = emptyList(), source = "SPOTIFY",
    coverImageUri = coverUrl, displaySongCount = trackCount, createdAt = timestamp, lastModified = timestamp,
)

internal fun mergeSpotifyLibrary(
    saved: List<Playlist>,
    summaries: Map<String, SpotifyUserPlaylistSummary>,
): List<Playlist> {
    if (summaries.isEmpty()) return saved
    val remaining = summaries.toMutableMap()
    val local = saved.map { playlist ->
        if (!playlist.id.startsWith("spotify_")) return@map playlist
        val remote = remaining.remove(playlist.id.removePrefix("spotify_")) ?: return@map playlist
        if (playlist.source != "SPOTIFY") return@map playlist
        playlist.copy(
            coverImageUri = playlist.coverImageUri ?: remote.coverUrl.takeIf {
                playlist.coverIconName == null && playlist.coverColorArgb == null
            },
            displaySongCount = remote.trackCount?.coerceAtLeast(playlist.songIds.size),
        )
    }
    return local + remaining.values.map { it.asPlaylist() }
}
