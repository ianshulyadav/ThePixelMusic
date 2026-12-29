package com.unshoo.pixelmusic.presentation.components

/** Keep codec qualifiers in the file details, separate from provider labels and logos. */
internal enum class StreamProvider(val displayName: String) {
    LOCAL("Local"),
    TELEGRAM("Telegram"),
    MONOCHROME("Monochrome"),
    APPLE("Apple Music"),
    SAAVN("JioSaavn"),
    YOUTUBE("YouTube");

    companion object {
        fun from(raw: String?): StreamProvider? {
            val name = raw?.substringBefore('(')?.trim()?.lowercase() ?: return null
            return when (name) {
                "local", "local storage", "local files" -> LOCAL
                "telegram", "telegram stream", "telegram audio" -> TELEGRAM
                "monochrome", "monochrome.tf" -> MONOCHROME
                "apple", "apple music", "apple_music", "applemusic" -> APPLE
                "jiosaavn", "jio saavn", "saavn" -> SAAVN
                "youtube", "youtube music", "youtube_music" -> YOUTUBE
                else -> null
            }
        }
    }
}
