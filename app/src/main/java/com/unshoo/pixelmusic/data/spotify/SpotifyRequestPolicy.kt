package com.unshoo.pixelmusic.data.spotify

import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext
import okhttp3.Response
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter

class SpotifySyncStopped(
    message: String,
    val statusCode: Int? = null,
    val isHardStop: Boolean = false,
) : IllegalStateException(message)

internal fun canRetrySpotifyRead(method: String, status: Int?, attempt: Int) =
    method == "GET" && attempt < 2 && (status == null || status in 500..599)

internal fun spotifyRetrySeconds(header: String?, now: Long): Long? {
    val value = header?.trim() ?: return null
    value.toLongOrNull()?.takeIf { it in 0..(Long.MAX_VALUE - now) / 1000 }?.let {
        return it.coerceAtLeast(1)
    }
    val date = runCatching {
        ZonedDateTime.parse(value, DateTimeFormatter.RFC_1123_DATE_TIME).toInstant().toEpochMilli()
    }.getOrNull() ?: return null
    return ((date - now + 999) / 1000).coerceAtLeast(1)
}

internal suspend fun SpotifyPreferences.checkSpotifyCooldown() {
    val remaining = spotifyRetryAt() - System.currentTimeMillis()
    if (remaining > 0) {
        throw SpotifySyncStopped(
            "Spotify requests paused. Try again in ${(remaining + 999) / 1000} seconds",
            isHardStop = true,
        )
    }
}

internal suspend fun SpotifyPreferences.checkSpotifyResponse(response: Response) {
    val code = response.code
    if (code == 401 || code == 403) {
        throw SpotifySyncStopped(
            "Spotify denied access (HTTP $code). Check your account connection",
            statusCode = code,
            isHardStop = true,
        )
    }
    if (code != 429 && code !in 500..599) return
    val now = System.currentTimeMillis()
    val seconds = spotifyRetrySeconds(response.header("Retry-After"), now)
        ?: if (code == 429) 300L else return
    withContext(NonCancellable) { deferSpotifyUntil(now + seconds * 1000) }
    val reason = if (code == 429) "Spotify rate limit" else "Spotify temporarily unavailable"
    throw SpotifySyncStopped(
        "$reason. Try again in $seconds seconds",
        statusCode = code,
        isHardStop = true,
    )
}
