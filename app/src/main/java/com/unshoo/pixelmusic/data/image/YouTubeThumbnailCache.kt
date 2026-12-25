package com.unshoo.pixelmusic.data.image

import java.util.Collections

/**
 * Bounded process-wide negative cache for YouTube video IDs whose high-res
 * `maxresdefault.jpg`, `sddefault.jpg`, or `hq720.jpg` thumbnail returned an error (typically 404).
 *
 * Tracks each quality tier separately so fallback steps cleanly:
 * `maxresdefault -> sddefault -> hqdefault -> mqdefault`.
 *
 * Shared across UI cards, preloading, OkHttp single-flight fallback, color extraction,
 * and MediaSession bitmap loading so a missing frame only pays a single HTTP 404 once per session.
 */
object YouTubeThumbnailCache {
    private const val MAX_MISSING_ENTRIES = 1024
    private val YTIMG_VI_REGEX =
        Regex("""i\.ytimg\.com/vi(?:_webp)?/([^/]+)/(maxresdefault|sddefault|hq720|hqdefault|mqdefault|default)""")
    private val IMG_YOUTUBE_VI_REGEX =
        Regex("""img\.youtube\.com/vi(?:_webp)?/([^/]+)/(maxresdefault|sddefault|hq720|hqdefault|mqdefault|default)""")

    // Keyed by "$videoId:$quality" so missing maxresdefault still allows trying sddefault before hqdefault.
    private val missingTiers: MutableSet<String> = Collections.synchronizedSet(
        Collections.newSetFromMap(
            object : LinkedHashMap<String, Boolean>(128, 0.75f, true) {
                override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Boolean>?): Boolean =
                    size > MAX_MISSING_ENTRIES
            }
        )
    )

    private fun matchYtImg(url: String?): MatchResult? {
        if (url.isNullOrBlank()) return null
        return YTIMG_VI_REGEX.find(url) ?: IMG_YOUTUBE_VI_REGEX.find(url)
    }

    fun extractVideoId(url: String?): String? =
        matchYtImg(url)?.groupValues?.getOrNull(1)

    fun extractQuality(url: String?): String? =
        matchYtImg(url)?.groupValues?.getOrNull(2)

    fun isHighResTier(quality: String?): Boolean =
        quality == "maxresdefault" || quality == "sddefault" || quality == "hq720"

    fun isMaxResUrl(url: String?): Boolean =
        isHighResTier(extractQuality(url))

    fun isTierMissing(videoId: String?, quality: String?): Boolean =
        !videoId.isNullOrBlank() && !quality.isNullOrBlank() && missingTiers.contains("$videoId:$quality")

    fun isMaxResMissing(videoId: String?): Boolean =
        isTierMissing(videoId, "maxresdefault")

    fun markTierMissing(videoId: String?, quality: String?) {
        if (!videoId.isNullOrBlank() && isHighResTier(quality)) {
            missingTiers.add("$videoId:$quality")
        }
    }

    fun markMaxResMissing(videoId: String?) {
        markTierMissing(videoId, "maxresdefault")
    }

    fun markMaxResMissingForUrl(url: String?) {
        val match = matchYtImg(url) ?: return
        val videoId = match.groupValues[1]
        val quality = match.groupValues[2]
        markTierMissing(videoId, quality)
    }

    fun rewriteIfMaxResMissing(url: String): String {
        val match = matchYtImg(url) ?: return url
        val videoId = match.groupValues[1]
        val quality = match.groupValues[2]
        if (!isHighResTier(quality) || !isTierMissing(videoId, quality)) {
            return url
        }
        return bestAvailableUrl(videoId, startingFrom = quality)
    }

    fun bestAvailableUrl(videoId: String, startingFrom: String = "maxresdefault"): String {
        val order = when (startingFrom) {
            "maxresdefault" -> listOf("maxresdefault", "sddefault", "hqdefault")
            "hq720" -> listOf("hq720", "sddefault", "hqdefault")
            "sddefault" -> listOf("sddefault", "hqdefault")
            else -> listOf("hqdefault")
        }
        for (tier in order) {
            if (!isHighResTier(tier) || !isTierMissing(videoId, tier)) {
                return "https://i.ytimg.com/vi/$videoId/$tier.jpg"
            }
        }
        return "https://i.ytimg.com/vi/$videoId/hqdefault.jpg"
    }

    fun fallbackCandidates(url: String): List<String> {
        val match = matchYtImg(url) ?: return listOf(url)
        val videoId = match.groupValues[1]
        val quality = match.groupValues[2]
        val orderedTiers = when (quality) {
            "maxresdefault" -> listOf("maxresdefault", "sddefault", "hqdefault", "mqdefault")
            "hq720" -> listOf("hq720", "sddefault", "hqdefault", "mqdefault")
            "sddefault" -> listOf("sddefault", "hqdefault", "mqdefault")
            "hqdefault" -> listOf("hqdefault", "mqdefault")
            else -> return listOf(url)
        }
        val candidates = orderedTiers
            .filter { tier -> !isHighResTier(tier) || !isTierMissing(videoId, tier) }
            .map { tier ->
                if (tier == quality) url else "https://i.ytimg.com/vi/$videoId/$tier.jpg"
            }
        return if (candidates.isNotEmpty()) candidates else listOf("https://i.ytimg.com/vi/$videoId/hqdefault.jpg")
    }

    fun clear() {
        missingTiers.clear()
    }
}
