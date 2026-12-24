package com.unshoo.pixelmusic.data.preferences

/** Network-specific streaming preference. High and Lossless use the best available fallback. */
enum class StreamingAudioQuality(val maxBitrateKbps: Int, val label: String) {
    AUTO(-1, "Auto (recommended)"),
    LOW(64, "Low (64 kbps)"),
    MEDIUM(128, "Medium (128 kbps)"),
    HIGH(256, "High"),
    LOSSLESS(0, "Lossless");

    /** Auto and explicit Lossless enable lossless upgrade probing; Low, Medium, and High stay non-lossless. */
    val prefersLossless: Boolean get() = this == LOSSLESS || this == AUTO

    companion object {
        /**
         * Parse stored preference. Unset values default to [AUTO].
         */
        fun fromName(name: String?): StreamingAudioQuality {
            return entries.find { it.name == name } ?: AUTO
        }

        fun forNetwork(
            wifi: StreamingAudioQuality,
            mobile: StreamingAudioQuality,
            metered: Boolean,
            forceHigh: Boolean,
        ): StreamingAudioQuality = when {
            !metered -> wifi
            !forceHigh -> mobile
            mobile == LOSSLESS || wifi == LOSSLESS -> LOSSLESS
            else -> HIGH
        }
    }
}
