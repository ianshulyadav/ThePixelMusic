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
}
