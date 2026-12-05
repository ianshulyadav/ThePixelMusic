package com.unshoo.pixelmusic.data.network.canvas

import com.google.gson.annotations.SerializedName
import retrofit2.Response
import retrofit2.http.GET
import retrofit2.http.Query

/**
 * Client for the public `/canvas` endpoint of artwork.boidu.dev, an unofficial third-party
 * service that returns the looping Spotify Canvas video for a track. Only its public HTTP
 * endpoint is used here; none of the service's source code is part of this project.
 */
interface CanvasApiService {

    @GET("canvas")
    suspend fun findCanvas(
        @Query("s") title: String,
        @Query("a") artist: String,
        @Query("al") album: String? = null,
        @Query("d") durationSeconds: Long? = null
    ): Response<CanvasResponse>

    /** Apple Music album artwork for a track, including the animated cover when the album has one. */
    @GET(".")
    suspend fun findAnimatedArtwork(
        @Query("s") title: String,
        @Query("a") artist: String,
        @Query("al") album: String? = null,
        @Query("d") durationSeconds: Long? = null
    ): Response<AnimatedArtworkResponse>

    companion object {
        const val BASE_URL = "https://artwork.boidu.dev/"
    }
}

data class CanvasResponse(
    @SerializedName("trackId") val trackId: String? = null,
    /** Direct portrait (9:16) MP4, or null when the track has no canvas. */
    @SerializedName("videoUrl") val videoUrl: String? = null,
    @SerializedName("error") val error: String? = null
)

data class AnimatedArtworkResponse(
    /** HLS playlist of the square animated cover; adapts its quality to the connection. */
    @SerializedName("animated") val animated: String? = null,
    /** Full-quality square MP4 (up to 2160x2160, heavy); used only when there is no playlist. */
    @SerializedName("videoUrl") val videoUrl: String? = null,
    @SerializedName("error") val error: String? = null
)
