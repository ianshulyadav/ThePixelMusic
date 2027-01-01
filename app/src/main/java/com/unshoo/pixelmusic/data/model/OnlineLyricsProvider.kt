package com.unshoo.pixelmusic.data.model

/**
 * All online lyrics providers supported by [com.unshoo.pixelmusic.data.repository.LyricsRepositoryImpl],
 * in their user-configurable priority order.
 */
enum class OnlineLyricsProvider(
    val storageKey: String,
    val displayName: String,
    val description: String,
) {
    BETTER_LYRICS(
        storageKey = "better_lyrics",
        displayName = "BetterLyrics",
        description = "Word-synced TTML from cached catalog"
    ),
    SPOTIFY(
        storageKey = "spotify",
        displayName = "Spotify",
        description = "Line-synced or plain (requires signed-in Spotify)"
    ),
    LRCLIB(
        storageKey = "lrclib",
        displayName = "LRCLIB",
        description = "Community synced & plain lyrics, instrumental breaks"
    ),
    LRC_RED(
        storageKey = "lrc_red",
        displayName = "lrc.red",
        description = "TTML word-synced, line-synced & plain lyrics"
    ),
    NETEASE(
        storageKey = "netease",
        displayName = "NetEase",
        description = "Synced lyrics & AMLL TTML word-synced lookup"
    ),
    KUGOU(
        storageKey = "kugou",
        displayName = "KuGou",
        description = "Synced LRC catalog"
    ),
    MORNYE(
        storageKey = "mornye",
        displayName = "Mornye (Zarz-LRC)",
        description = "Syllable, line-synced & plain lyrics"
    ),
    YOUTUBE_MUSIC(
        storageKey = "youtube_music",
        displayName = "YouTube Music",
        description = "Plain lyrics for YouTube tracks"
    );

    companion object {
        val defaultOrder: List<OnlineLyricsProvider> = listOf(
            BETTER_LYRICS,
            SPOTIFY,
            LRCLIB,
            LRC_RED,
            NETEASE,
            KUGOU,
            MORNYE,
            YOUTUBE_MUSIC,
        )

        val defaultOrderSerialized: String = serialize(defaultOrder)

        private val byKey: Map<String, OnlineLyricsProvider> =
            entries.associateBy { it.storageKey }

        fun fromStorageKey(key: String): OnlineLyricsProvider? =
            byKey[key.trim().lowercase()]

        /**
         * Parses a stored order string into a complete, duplicate-free list containing every
         * [OnlineLyricsProvider]. Also migrates the legacy single-provider keys (`"lrclib"`,
         * `"lrc_red"`, `"mornye"`).
         */
        fun parseOrder(raw: String?): List<OnlineLyricsProvider> {
            val cleaned = raw?.trim().orEmpty()
            if (cleaned.isEmpty()) return defaultOrder

            // Preserve the historical preset order for users upgrading from single-key storage.
            val legacy = when (cleaned.lowercase()) {
                "lrclib" -> defaultOrder
                "lrc_red" -> listOf(
                    LRC_RED, BETTER_LYRICS, SPOTIFY, LRCLIB,
                    NETEASE, KUGOU, MORNYE, YOUTUBE_MUSIC
                )
                "mornye" -> listOf(
                    MORNYE, SPOTIFY, LRCLIB, BETTER_LYRICS,
                    LRC_RED, NETEASE, KUGOU, YOUTUBE_MUSIC
                )
                else -> null
            }
            if (legacy != null) return legacy

            val parsed = cleaned
                .split(',')
                .mapNotNull(::fromStorageKey)
                .distinct()

            if (parsed.isEmpty()) return defaultOrder
            val missing = defaultOrder.filterNot { it in parsed }
            return parsed + missing
        }

        fun serialize(order: List<OnlineLyricsProvider>): String {
            val normalized = order.distinct().let { unique ->
                unique + defaultOrder.filterNot { it in unique }
            }
            return normalized.joinToString(",") { it.storageKey }
        }

        fun formatSummary(raw: String?, maxShown: Int = 3): String {
            val order = parseOrder(raw)
            val head = order.take(maxShown).joinToString(" → ") { it.displayName }
            val remaining = order.size - maxShown
            return if (remaining > 0) "$head → +$remaining more" else head
        }
    }
}
