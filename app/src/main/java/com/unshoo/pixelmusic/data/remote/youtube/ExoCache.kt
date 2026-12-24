package com.unshoo.pixelmusic.data.remote.youtube

import android.content.Context
import androidx.media3.common.util.UnstableApi
import androidx.media3.database.StandaloneDatabaseProvider
import androidx.media3.datasource.cache.LeastRecentlyUsedCacheEvictor
import androidx.media3.datasource.cache.SimpleCache
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File

@UnstableApi
class ExoCache(
    private val context: Context,
    private val userPreferencesRepository: com.unshoo.pixelmusic.data.preferences.UserPreferencesRepository? = null
) {
    private val cacheDir: File by lazy {
        val target = cacheDirectory(context)
        migrateLegacyCacheDir(legacyCacheDirectory(context), target)
        target
    }

    val cache: SimpleCache by lazy {
        val configuredSize = try {
            userPreferencesRepository?.let { repo ->
                runBlocking {
                    withTimeoutOrNull(500L) {
                        repo.exoCacheSizeBytesFlow.first()
                    }
                }
            } ?: Constants.ExoPlayer.Cache.SIZE
        } catch (_: Throwable) {
            Constants.ExoPlayer.Cache.SIZE
        }
        val cacheEvictor = LeastRecentlyUsedCacheEvictor(configuredSize)
        SimpleCache(
            cacheDir,
            cacheEvictor,
            databaseProvider
        )
    }

    fun clear() {
        SimpleCache.delete(cacheDir, databaseProvider)
        runCatching { legacyCacheDirectory(context).deleteRecursively() }
    }

    fun release() {
        cache.release()
    }

    private val databaseProvider by lazy { StandaloneDatabaseProvider(context) }

    companion object {
        fun cacheDirectory(context: Context): File =
            File(context.noBackupFilesDir, Constants.ExoPlayer.Cache.NAME)

        fun legacyCacheDirectory(context: Context): File =
            File(context.cacheDir, Constants.ExoPlayer.Cache.NAME)

        /** Moves the legacy `cacheDir` ExoCache into `noBackupFilesDir` without orphaning cached audio. */
        internal fun migrateLegacyCacheDir(legacyDir: File, targetDir: File): Boolean = runCatching {
            if (!legacyDir.exists()) return@runCatching false
            if (legacyDir.canonicalPath == targetDir.canonicalPath) return@runCatching false
            val targetHasData = targetDir.exists() && !targetDir.list().isNullOrEmpty()
            if (targetHasData) {
                legacyDir.deleteRecursively()
                return@runCatching false
            }
            targetDir.parentFile?.mkdirs()
            if (targetDir.exists()) targetDir.deleteRecursively()
            if (legacyDir.renameTo(targetDir)) return@runCatching true
            val copied = legacyDir.copyRecursively(targetDir, overwrite = true)
            if (copied) {
                legacyDir.deleteRecursively()
            }
            copied
        }.getOrDefault(false)
    }
}
