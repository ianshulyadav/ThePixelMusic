package com.unshoo.pixelmusic.data.repository

import com.unshoo.pixelmusic.data.model.OnlineLyricsProvider

/** Walks online providers in priority order and stops at the first usable result. */
internal suspend fun <T : Any> firstOnlineMatch(
    order: List<OnlineLyricsProvider>,
    fetch: suspend (OnlineLyricsProvider) -> T?
): T? {
    for (provider in order) {
        fetch(provider)?.let { return it }
    }
    return null
}
