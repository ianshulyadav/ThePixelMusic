package com.unshoo.pixelmusic.data.repository

/** Only start the fallback request when the preferred provider has no usable result. */
internal suspend fun <T : Any> firstOnlineMatch(
    lastwaveFirst: Boolean,
    lrclib: suspend () -> T?,
    lastwave: suspend () -> T?
): T? = if (lastwaveFirst) lastwave() ?: lrclib() else lrclib() ?: lastwave()
