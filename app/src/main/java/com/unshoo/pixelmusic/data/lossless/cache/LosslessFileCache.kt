package com.unshoo.pixelmusic.data.lossless.cache

import android.content.Context
import android.net.Uri
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import timber.log.Timber
import java.io.File

/**
 * Manages complete-file disk caching for lossless audio streams (FLAC).
 *
 * Unlike chunked byte-range caching (CacheDataSource) which chokes on third-party CDNs,
 * this cache stores complete contiguous audio files. A track is only served from cache
 * when 100% of its bytes have been sequentially captured. Replays and seeks are instant
 * with 0 MB network data used and zero cache-seam cutouts.
 */
object LosslessFileCache {
    private const val TAG = "LosslessFileCache"
    private const val DIR_NAME = "lossless_cache"
    private const val MAX_CACHE_BYTES = 1_500L * 1024 * 1024 // 1.5 GB limit
    // Only reuse a completed file for a signed URL that actually produced it. A source
    // switch can resolve the same media ID to a different recording or encoding.
    private val captureUrls = object : LinkedHashMap<String, String>() {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, String>?): Boolean = size > 128
    }
    private const val MIN_VALID_FLAC_BYTES = 64 * 1024L // Minimum 64 KB

    fun getCacheDir(context: Context): File {
        val dir = File(context.cacheDir, DIR_NAME)
        if (!dir.exists()) dir.mkdirs()
        return dir
    }

    fun cleanKey(rawKey: String): String {
        return rawKey.removePrefix("youtube_")
            .removePrefix("monochrome_")
            .replace(Regex("[^a-zA-Z0-9._-]"), "_")
            .take(64)
    }

    fun extractCacheKey(uri: Uri): String? {
        val uriStr = uri.toString()
        val scheme = uri.scheme
        return when {
            scheme == "youtube" -> uri.host?.takeIf { it.isNotBlank() } ?: uriStr.removePrefix("youtube://")
            scheme == "monochrome" -> uri.host?.takeIf { it.isNotBlank() } ?: uriStr.removePrefix("monochrome://")
            uriStr.contains("monochrome.st/track/") -> uriStr.substringAfterLast("/").substringBefore("?").substringBefore("/")
            scheme == "deezer" -> uri.getQueryParameter("track_id") ?: uri.host
            scheme == "tidal-dash" -> uri.getQueryParameter("track_id") ?: uri.host
            uri.path?.endsWith(".flac", ignoreCase = true) == true -> uri.lastPathSegment?.removeSuffix(".flac")
            else -> null
        }?.let(::cleanKey)
    }

    /**
     * Returns the complete cached file on disk if it exists and is valid, updating its access time.
     */
    fun getCompleteFile(context: Context, key: String): File? {
        if (key.isBlank()) return null
        val clean = cleanKey(key)
        val file = File(getCacheDir(context), "$clean.flac")
        if (file.isFile && file.length() >= MIN_VALID_FLAC_BYTES) {
            file.setLastModified(System.currentTimeMillis())
            return file
        }
        return null
    }

    fun listCompleteFiles(context: Context): List<File> =
        getCacheDir(context).listFiles { file ->
            file.isFile && file.extension == "flac" && file.length() >= MIN_VALID_FLAC_BYTES
        }?.toList().orEmpty()

    /**
     * Atomically commits a fully captured temp file into the permanent complete-file cache.
     */
    @Synchronized
    fun commitFile(context: Context, key: String, tempFile: File, expectedLength: Long = 0L, sourceUrl: String? = null) {
        if (tempFile.length() < MIN_VALID_FLAC_BYTES || (expectedLength > 0 && tempFile.length() != expectedLength)) {
            tempFile.delete()
            return
        }
        val clean = cleanKey(key)
        val dest = File(getCacheDir(context), "$clean.flac")
        if (tempFile.renameTo(dest)) {
            if (sourceUrl == null) captureUrls.remove(clean) else captureUrls[clean] = sourceUrl
            dest.setLastModified(System.currentTimeMillis())
            trimCacheAsync(context)
        } else {
            tempFile.delete()
        }
    }

    @Synchronized
    internal fun capturedFrom(key: String, url: String): Boolean = captureUrls[cleanKey(key)] == url

    // Open under the commit lock so a source change cannot replace the file between
    // checking the URL and acquiring the handle. Copying and tagging happen outside it.
    @Synchronized
    internal fun openMatchingCapture(context: Context, key: String, url: String): java.io.FileInputStream? {
        if (!capturedFrom(key, url)) return null
        return try {
            getCompleteFile(context, key)?.inputStream()
        } catch (_: java.io.IOException) {
            null // An evicted entry can still be fetched normally.
        }
    }

    private val trimScope = CoroutineScope(kotlinx.coroutines.SupervisorJob() + Dispatchers.IO)
    private val trimMutex = kotlinx.coroutines.sync.Mutex()

    private fun trimCacheAsync(context: Context) {
        val appContext = context.applicationContext
        trimScope.launch {
            if (!trimMutex.tryLock()) return@launch
            try {
                val dir = getCacheDir(appContext)
                val files = dir.listFiles { f -> f.isFile && f.name.endsWith(".flac") } ?: return@launch
                var totalBytes = files.sumOf { it.length() }
                if (totalBytes > MAX_CACHE_BYTES) {
                    val sorted = files.sortedBy { it.lastModified() }
                    for (file in sorted) {
                        if (totalBytes <= MAX_CACHE_BYTES) break
                        val size = file.length()
                        if (file.delete()) {
                            totalBytes -= size
                        }
                    }
                }
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                Timber.tag(TAG).w(e, "trimCacheAsync failed")
            } finally {
                trimMutex.unlock()
            }
        }
    }

    @Synchronized
    fun clear(context: Context) {
        captureUrls.clear()
        try {
            getCacheDir(context).deleteRecursively()
        } catch (_: Exception) {}
    }
}

