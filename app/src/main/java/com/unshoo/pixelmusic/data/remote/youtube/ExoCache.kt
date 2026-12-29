package com.unshoo.pixelmusic.data.remote.youtube

import android.content.Context
import androidx.media3.common.util.UnstableApi
import androidx.media3.database.StandaloneDatabaseProvider
import androidx.media3.datasource.cache.Cache
import androidx.media3.datasource.cache.CacheEvictor
import androidx.media3.datasource.cache.CacheSpan
import androidx.media3.datasource.cache.SimpleCache
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.io.File
import java.util.TreeSet

/**
 * Cache evictor whose budget can be changed at runtime.
 *
 * Ported from the reference app (Saurav-02/PixelMusic, `DynamicLruCacheEvictor`).
 *
 * Why this exists: [SimpleCache] takes its evictor at construction time, and Media3's stock
 * [androidx.media3.datasource.cache.LeastRecentlyUsedCacheEvictor] has a fixed budget. Because of
 * that, the old ExoCache had to know the user's configured cache size *before* it could build the
 * cache, and it resolved that value with a `runBlocking { ... .first() }` DataStore read sitting
 * inside a `by lazy` initialiser. Whichever thread touched `.cache` first therefore paid a
 * blocking preference read (bounded at 500 ms) plus the SimpleCache index scan - and the two
 * callers that touch it first are MusicService's `buildPlayer()` during service creation and the
 * first cached-stream lookup, i.e. the cold-start-to-first-playback path.
 *
 * With a mutable budget the cache can be constructed immediately with the documented default and
 * the persisted value (and every later change from Settings) can be applied asynchronously, so
 * nothing ever blocks to read it.
 */
@UnstableApi
internal class DynamicLruCacheEvictor(
    @Volatile private var maxBytes: Long
) : CacheEvictor {

    // Most-recently-touched spans are last; the first element is the next eviction candidate.
    private val leastRecentlyUsed = TreeSet<CacheSpan> { span1, span2 ->
        val lastTouchTimestampDelta = span1.lastTouchTimestamp - span2.lastTouchTimestamp
        if (lastTouchTimestampDelta == 0L) {
            span1.compareTo(span2)
        } else {
            if (lastTouchTimestampDelta < 0) -1 else 1
        }
    }

    @Volatile
    private var currentSize: Long = 0

    override fun requiresCacheSpanTouches(): Boolean = true

    override fun onCacheInitialized() = Unit

    override fun onStartFile(cache: Cache, cacheKey: String, position: Long, length: Long) {
        // -1L is C.LENGTH_UNSET (an int constant, so no direct Long comparison).
        if (length != -1L) {
            evictCache(cache, length)
        }
    }

    override fun onSpanAdded(cache: Cache, span: CacheSpan) {
        leastRecentlyUsed.add(span)
        currentSize += span.length
        evictCache(cache, 0)
    }

    override fun onSpanRemoved(cache: Cache, span: CacheSpan) {
        leastRecentlyUsed.remove(span)
        currentSize -= span.length
    }

    override fun onSpanTouched(cache: Cache, oldSpan: CacheSpan, newSpan: CacheSpan) {
        onSpanRemoved(cache, oldSpan)
        onSpanAdded(cache, newSpan)
    }

    /**
     * Applies a new budget.
     *
     * Deliberately does *not* trim here: [leastRecentlyUsed] is only ever mutated from inside the
     * evictor callbacks, which [SimpleCache] serialises under its own lock. Touching it from the
     * preference collector would either corrupt the TreeSet or (if a lock were introduced) risk a
     * lock-order inversion against SimpleCache's lock. The new budget is instead enforced on the
     * very next cache write, which is where every other eviction already happens.
     */
    fun updateMaxBytes(newMaxBytes: Long) {
        maxBytes = newMaxBytes.coerceAtLeast(0L)
    }

    private fun evictCache(cache: Cache, requiredSpace: Long) {
        while (currentSize + requiredSpace > maxBytes && leastRecentlyUsed.isNotEmpty()) {
            runCatching { cache.removeSpan(leastRecentlyUsed.first()) }
                .onFailure { leastRecentlyUsed.pollFirst() }
        }
    }
}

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

    /**
     * Cache budget starts at the documented default and is corrected asynchronously from
     * [UserPreferencesRepository.exoCacheSizeBytesFlow] (see [applyConfiguredCacheSize]).
     * Default matches the preference default exactly, so the only observable difference is that
     * a user who lowered the limit sees the trim a few milliseconds later - never a blocked thread.
     */
    private val evictor = DynamicLruCacheEvictor(Constants.ExoPlayer.Cache.SIZE)

    private val cacheScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    @Volatile
    private var cacheSizeObserverStarted = false

    val cache: SimpleCache by lazy {
        val simpleCache = SimpleCache(
            cacheDir,
            evictor,
            databaseProvider
        )
        applyConfiguredCacheSize()
        simpleCache
    }

    /**
     * Collects the persisted cache-size preference off the cache-construction path and pushes each
     * value into [evictor]. This keeps the existing "ExoPlayer cache size" setting working (and
     * makes it apply live instead of only on next process start) without a blocking read.
     */
    private fun applyConfiguredCacheSize() {
        val repo = userPreferencesRepository ?: return
        if (cacheSizeObserverStarted) return
        cacheSizeObserverStarted = true
        cacheScope.launch {
            runCatching {
                repo.exoCacheSizeBytesFlow.collect { configuredBytes ->
                    evictor.updateMaxBytes(configuredBytes)
                }
            }
        }
    }

    fun clear() {
        SimpleCache.delete(cacheDir, databaseProvider)
        runCatching { legacyCacheDirectory(context).deleteRecursively() }
    }

    fun release() {
        runCatching { cache.release() }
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
