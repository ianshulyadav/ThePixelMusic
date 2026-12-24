package com.unshoo.pixelmusic.data.service.player

/**
 * One rule for the SimpleCache key of a streamed track, shared by the player and the
 * queue preloader: video id plus format (itag), or the source for non-YouTube
 * CDNs. Keying by video id alone let a refreshed URL in a different format (Opus vs AAC, or a
 * JioSaavn file) stitch onto the old format's cached spans: corrupt audio, parser errors and a
 * reload loop. Same-format refreshes keep reusing the cached bytes.
 */
object StreamCacheKeys {
    private val ITAG = Regex("""[?&]itag=(\d+)""")
    private val FORMAT_RANK = mapOf(
        "774" to 0,
        "141" to 1,
        "251" to 2,
        "140" to 3,
        "250" to 4,
        "249" to 5,
    )

    fun forStream(videoId: String, url: String?): String {
        if (url.isNullOrBlank() || !url.startsWith("http")) return videoId
        val tag = when {
            url.contains("saavncdn.com") || url.contains("jiosaavn.com") -> {
                // Different Saavn recordings and bitrate variants must never share cached bytes.
                val path = url.substringBefore('?').substringAfter("://").substringAfter('/')
                "saavn_" + java.util.UUID.nameUUIDFromBytes(path.toByteArray())
            }
            else -> ITAG.find(url)?.groupValues?.get(1)
        }
        return if (tag.isNullOrBlank()) videoId else "$videoId#$tag"
    }

    /** Returns cached sibling keys belonging to [videoId], highest-quality known format first. */
    fun matchingKeys(videoId: String, allKeys: Collection<String>): List<String> {
        val prefix = "$videoId#"
        return allKeys
            .filter { it == videoId || it.startsWith(prefix) }
            .sortedBy { key ->
                val tag = key.substringAfter('#', missingDelimiterValue = "")
                FORMAT_RANK[tag] ?: Int.MAX_VALUE
            }
    }
}
