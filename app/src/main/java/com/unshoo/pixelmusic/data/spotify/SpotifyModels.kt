package com.unshoo.pixelmusic.data.spotify

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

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
    val trackCount: Int = 0,
)
