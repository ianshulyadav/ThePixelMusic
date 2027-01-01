package com.unshoo.pixelmusic.data.repository

import com.unshoo.pixelmusic.data.model.OnlineLyricsProvider

/**
 * Walks online providers in priority order, keeping the highest quality tier found and stopping
 * early once [targetTier] is reached. Inside the same tier, earlier providers win.
 */
internal suspend fun <T : Any> bestOnlineMatch(
    order: List<OnlineLyricsProvider>,
    targetTier: Int,
    tier: (T) -> Int,
    skip: (provider: OnlineLyricsProvider, hasMatch: Boolean) -> Boolean = { _, _ -> false },
    fetch: suspend (OnlineLyricsProvider) -> T?
): T? {
    var best: T? = null
    var bestTier = 0
    for (provider in order) {
        if (skip(provider, best != null)) continue
        val found = fetch(provider) ?: continue
        val foundTier = tier(found)
        if (foundTier > bestTier) {
            best = found
            bestTier = foundTier
            if (bestTier >= targetTier) return best
        }
    }
    return best
}

/** Walks online providers in priority order and stops at the first usable result. */
internal suspend fun <T : Any> firstOnlineMatch(
    order: List<OnlineLyricsProvider>,
    fetch: suspend (OnlineLyricsProvider) -> T?
): T? = bestOnlineMatch(
    order = order,
    targetTier = 1,
    tier = { 1 },
    fetch = fetch
)
