package com.unshoo.pixelmusic.data.storage

import android.content.Context
import java.io.File

/** Complete files from automatic offline caching, separate from permanent downloads. */
internal object AutoSongCache {
    private val videoId = Regex("[A-Za-z0-9_-]{11}")

    fun directory(context: Context) = File(context.cacheDir, "auto_audio")

    fun file(directory: File, id: String): File? =
        if (videoId.matches(id)) File(directory, "$id.audio") else null

    fun find(context: Context, id: String): File? =
        file(directory(context), id)?.takeIf { it.isFile && it.length() > 0L }

    fun completeFiles(directory: File): List<File> = directory.listFiles { file ->
        file.extension == "audio" && videoId.matches(file.nameWithoutExtension) &&
            file.isFile && file.length() > 0L
    }?.toList().orEmpty()

    /** True when [uri] points to an automatic offline-fallback cache file (not a user download). */
    fun isAutoCachedUri(uri: String?): Boolean {
        if (uri.isNullOrBlank()) return false
        val normalized = uri.replace('\\', '/')
        if (!normalized.contains("/auto_audio/")) return false
        val fileName = normalized.substringAfterLast('/').substringBefore('?')
        return fileName.endsWith(".audio") && videoId.matches(fileName.removeSuffix(".audio"))
    }
}
