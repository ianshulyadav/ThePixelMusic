package com.unshoo.pixelmusic.data.repository

/** Only start the fallback request when the preferred provider has no usable result. */
internal suspend fun <T : Any> firstOnlineMatch(
    lrcRedFirst: Boolean,
    lrclib: suspend () -> T?,
    lrcRed: suspend () -> T?
): T? = if (lrcRedFirst) lrcRed() ?: lrclib() else lrclib() ?: lrcRed()
