package com.unshoo.pixelmusic.data.network.lyrics

import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import retrofit2.HttpException
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter

/** One gate per host, shared by prefetch, automatic and manual lookups. */
internal class LyricsRequestGate(private val now: () -> Long = System::currentTimeMillis) {
    private val mutex = Mutex()
    private var nextRequest = 0L
    private var blockedUntil = 0L

    suspend fun <T> request(block: suspend () -> T?): T? = mutex.withLock {
        if (now() < blockedUntil) throw LyricsRateLimited()
        delay((nextRequest - now()).coerceIn(0, 300))
        nextRequest = now() + 300
        try {
            block()
        } catch (error: HttpException) {
            when (error.code()) {
                404 -> null
                429 -> {
                    val retry = error.response()?.headers()?.get("Retry-After")?.trim()
                    val time = now()
                    blockedUntil = retry?.toLongOrNull()?.takeIf { it in 0..(Long.MAX_VALUE - time) / 1000 }
                        ?.let { time + it * 1000 }
                        ?: runCatching { ZonedDateTime.parse(retry, DateTimeFormatter.RFC_1123_DATE_TIME).toInstant().toEpochMilli() }
                            .getOrNull() ?: (time + 60_000)
                    throw LyricsRateLimited()
                }
                else -> throw error
            }
        }
    }
}

internal class LyricsRateLimited : Exception()
