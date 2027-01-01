package com.unshoo.pixelmusic.data.repository

import android.content.Context
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.provider.MediaStore
import android.provider.OpenableColumns
import android.util.Log
import android.util.LruCache
import androidx.core.net.toUri
import com.google.gson.Gson
import com.kyant.taglib.TagLib
import com.unshoo.pixelmusic.R
import com.unshoo.pixelmusic.data.database.MusicDao
import com.unshoo.pixelmusic.data.model.Lyrics
import com.unshoo.pixelmusic.data.model.SyncedLine
import com.unshoo.pixelmusic.data.model.LyricsSourcePreference
import com.unshoo.pixelmusic.data.model.OnlineLyricsProvider
import com.unshoo.pixelmusic.data.model.Song
import com.unshoo.pixelmusic.data.network.lyrics.LrcLibApiService
import com.unshoo.pixelmusic.data.network.lyrics.LrcLibResponse
import com.unshoo.pixelmusic.data.network.lyrics.LrcRedClient
import com.unshoo.pixelmusic.data.network.lyrics.LyricsProviderBackoff
import com.unshoo.pixelmusic.utils.LyricsImportSecurity
import com.unshoo.pixelmusic.utils.LyricsImportValidationResult
import com.unshoo.pixelmusic.utils.LogUtils
import com.unshoo.pixelmusic.utils.LyricsUtils
import com.unshoo.pixelmusic.utils.NetworkRetryUtils
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import retrofit2.HttpException
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.text.Normalizer
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.abs
import okhttp3.OkHttpClient
import okhttp3.Request

import java.util.concurrent.atomic.AtomicInteger
import com.unshoo.pixelmusic.data.network.lyrics.LyricsRequestGate
import com.unshoo.pixelmusic.data.network.lyrics.LyricsRateLimited
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import com.unshoo.pixelmusic.data.preferences.dataStore
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit

private fun Lyrics.isValid(): Boolean = !synced.isNullOrEmpty() || !plain.isNullOrEmpty()

/**
 * LyricsData for JSON disk cache (matches Rhythm's format)
 */
private data class LyricsData(
    val plainLyrics: String?,
    val syncedLyrics: String?,
    val wordByWordLyrics: String? = null,
    val provider: String? = null
) {
    fun hasLyrics(): Boolean =
        !plainLyrics.isNullOrBlank() ||
            !syncedLyrics.isNullOrBlank() ||
            !wordByWordLyrics.isNullOrBlank()
}

private data class RemoteSearchStrategy(
    val name: String,
    val request: suspend () -> Array<LrcLibResponse>?
)

private enum class RemoteLyricsMatchMode {
    AUTOMATIC,
    CANDIDATE
}

private data class RemoteLyricsMatch(
    val response: LrcLibResponse,
    val score: Int
)

@Singleton
class LyricsRepositoryImpl @Inject constructor(
    @ApplicationContext private val context: Context,
    private val lrcLibApiService: LrcLibApiService,
    private val lyricsDao: com.unshoo.pixelmusic.data.database.LyricsDao,
    private val okHttpClient: OkHttpClient,
    private val onlineLyricsOrder: Flow<String> = flowOf(OnlineLyricsProvider.defaultOrderSerialized),
    private val spotifyAccountRepository: com.unshoo.pixelmusic.data.spotify.SpotifyAccountRepository? = null
) : LyricsRepository {


    companion object {
        private const val TAG = "LyricsRepository"
        
        // Cache sizes (matching Rhythm)
        private const val MAX_LYRICS_CACHE_SIZE = 150
        
        private const val LRC_RED = LrcRedClient.PROVIDER_NAME
        private const val AMLLDB_NCM_LYRICS_BASE_URL = "https://amlldb.bikonoo.com/lyrics/ncm-lyrics/"
        private const val BETTER_LYRICS_URL = "https://lyrics-api.boidu.dev/getLyrics"
        private const val KUGOU_BASE_URL = "https://krcs.kugou.com"
        private const val NETEASE_BASE_URL = "https://music.163.com/api"
        private const val NETEASE_REFERER = "https://music.163.com"
        private const val EXTRA_PROVIDER_TIMEOUT_MS = 8_000L
        private const val REMOTE_SOURCE_PREFIX = "remote:"
        private const val KEY_PROVIDER_ARTIST_PURGE = "provider_artist_purge_v1"
        private const val KEY_LASTWAVE_REMOVAL_PURGE = "lastwave_removal_purge_v1"
        private const val LEGACY_LASTWAVE_PROVIDER = "Lastwave Lyrics"
        private const val PROVIDER_LRCLIB = "LRCLIB"
        private const val PROVIDER_LOCAL_FILE = "Local file"
        private const val PROVIDER_SONG_FILE = "Song file"
        private const val PROVIDER_MANUAL = "Added by you"
        private const val BREAK_MIN_GAP_MS = 3_000L
        private const val BREAK_MATCH_SLACK_MS = 2_000L
        private const val BREAK_LAST_WORD_MS = 700L
        private const val TIER_PLAIN = 1
        private const val TIER_LINE_SYNCED = 2
        private const val TIER_WORD_SYNCED = 3
        private const val NETWORK_RETRY_ATTEMPTS = 3
        private const val NETWORK_RETRY_INITIAL_DELAY_MS = 500L

        private val BRACKETED_QUALIFIER_REGEX = Regex("""[\(\[\{]([^)\]\}]*)[\)\]\}]""")
        private val FEATURE_QUALIFIER_REGEX = Regex("""\b(feat(?:uring)?|ft)\.?\b""", RegexOption.IGNORE_CASE)
        private val TITLE_SEPARATOR_REGEX = Regex("""\s+[-\u2013\u2014:]\s+""")
        private val TIMING_VARIANT_KEYWORDS = setOf(
            "remix",
            "mix",
            "mashup",
            "bootleg",
            "edit",
            "extended",
            "radio",
            "club",
            "vip",
            "dub",
            "live",
            "acoustic",
            "unplugged",
            "sped",
            "slowed",
            "nightcore",
            "instrumental",
            "karaoke",
            "cover",
            "demo",
            "version",
            "rework",
            "flip",
            "refix"
        )
        private val TITLE_DROP_QUALIFIERS = setOf(
            "explicit",
            "clean",
            "mono",
            "stereo",
            "official audio",
            "official video"
        )
        private val UNKNOWN_ARTISTS = setOf(
            "",
            "<unknown>",
            "unknown",
            "unknown artist",
            "various artists",
            "various"
        )
        private val ARTIST_CONNECTOR_TOKENS = setOf(
            "feat",
            "featuring",
            "ft",
            "and",
            "with",
            "x",
            "vs",
            "the"
        )
    }

    // Thread-safe LRU cache to avoid race conditions across concurrent lyrics requests.
    private val lyricsCache = LruCache<String, Lyrics>(MAX_LYRICS_CACHE_SIZE)

    // Gson for JSON cache
    private val gson = Gson()

    private fun providerError(error: Exception): LyricsException? {
        val message = when {
            error is CancellationException -> throw error
            error is LyricsRateLimited -> R.string.lrclib_busy
            error is HttpException && error.code() == 402 -> R.string.lrclib_denied
            else -> return null
        }
        return LyricsException(context.getString(message), error)
    }

    private val lrclibGate = LyricsRequestGate()
    private val lrcRedGate = LyricsRequestGate()
    // Negative cache for providers that keep failing (401/404/empty search). See LyricsProviderBackoff.
    private val lyricsBackoff = LyricsProviderBackoff()

    private suspend fun runStrategies(strategies: List<RemoteSearchStrategy>): List<LrcLibResponse> {
        for (strategy in strategies) {
            val results = lrclibGate.request { strategy.request() }.orEmpty().filter(::hasLyrics)
            if (results.isNotEmpty()) {
                Log.d(TAG, "Lyrics match via ${strategy.name}")
                return results.distinctBy { it.id }
            }
        }
        return emptyList()
    }

    private suspend fun lrcRed(title: String, artist: String?, song: Song? = null): LyricsSearchResult? {
        if (title.isBlank()) return null
        val query = listOfNotNull(
            title.trim().takeIf { it.isNotBlank() },
            artist?.trim()?.takeIf { it.isNotBlank() },
        ).joinToString(" ")
        val backoffKey = "lrcred:" + query.lowercase()
        if (lyricsBackoff.isSuppressed(backoffKey)) return null
        try {
            val fetched = lrcRedGate.request {
                LrcRedClient.fetch(
                    client = okHttpClient,
                    query = query,
                    title = title,
                    artist = artist,
                    durationMs = song?.duration ?: 0L,
                )
            }
            if (fetched == null) {
                // Search answered without a usable hit: don't ask again for this query for a while.
                lyricsBackoff.markFailed(backoffKey, LyricsProviderBackoff.TTL_EMPTY_RESULT_MS)
                return null
            }
            lyricsBackoff.markSucceeded(backoffKey)
            val raw = fetched.lyrics.syncedLrc?.takeIf { it.isNotBlank() }
                ?: fetched.lyrics.plainText?.takeIf { it.isNotBlank() }
                ?: return null
            val parsed = parsedProviderLyrics(raw, LRC_RED) ?: return null
            return LyricsSearchResult(fetched.toRecord(), parsed.lyrics.copy(provider = LRC_RED), raw)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.d(TAG, "lrc.red unavailable, falling back", e)
            return null
        }
    }

    private suspend fun <T> withNetworkRetry(
        operationName: String,
        maxAttempts: Int = NETWORK_RETRY_ATTEMPTS,
        initialDelayMs: Long = NETWORK_RETRY_INITIAL_DELAY_MS,
        shouldRetry: (Throwable) -> Boolean = { it is IOException || (it is HttpException && (it.code() == 429 || it.code() >= 500)) },
        block: suspend () -> T
    ): T {
        return NetworkRetryUtils.withNetworkRetry(
            operationName = operationName,
            maxAttempts = maxAttempts,
            initialDelayMs = initialDelayMs,
            shouldRetry = shouldRetry,
            onRetry = { attempt, attempts, throwable ->
                Log.d(
                    TAG,
                    "Retrying $operationName after failure ($attempt/$attempts): ${throwable.message}"
                )
            },
            block = block
        )
    }

    private fun Int.isRetryableHttpStatusCode(): Boolean {
        return this == 429 || this in 500..599
    }

    /**
     * Main lyrics fetching method with source preference support (matching Rhythm)
     */
    override suspend fun getLyrics(
        song: Song,
        sourcePreference: LyricsSourcePreference,
        forceRefresh: Boolean
    ): Lyrics? = withContext(Dispatchers.IO) {
        purgeUnverifiedProviderMatchesOnce()
        val cacheKey = generateCacheKey(song.id)
        val isNeteaseTrack = isNeteaseSong(song)
        
        Log.d(TAG, "===== FETCH LYRICS START: ${song.displayArtist} - ${song.title} (forceRefresh=$forceRefresh, source=$sourcePreference) =====")

        // Check in-memory cache unless force refresh (early return - matching Rhythm)
        if (!forceRefresh && !isNeteaseTrack) {
            lyricsCache.get(cacheKey)?.let { cached ->
                Log.d(TAG, "===== RETURNING IN-MEMORY CACHED LYRICS =====")
                return@withContext cached
            }
            Log.d(TAG, "===== NO IN-MEMORY CACHE HIT, proceeding to fetch =====")
        } else if (!forceRefresh && isNeteaseTrack) {
            Log.d(TAG, "===== BYPASSING IN-MEMORY CACHE FOR NETEASE TRACK =====")
        } else {
            Log.d(TAG, "===== FORCE REFRESH - BYPASSING IN-MEMORY CACHE =====")
        }

        if (!forceRefresh) {
            loadStoredLyrics(song, cacheKey, includeMemoryCache = false)?.let { stored ->
                val storedLyrics = stored.first
                val shouldTrySyncUpgrade = sourcePreference == LyricsSourcePreference.API_FIRST &&
                    lyricsQualityTier(storedLyrics) == TIER_PLAIN &&
                    isRemoteStoredLyrics(song) &&
                    !lyricsBackoff.isSuppressed("sync_upgrade:${song.id}")
                if (shouldTrySyncUpgrade) {
                    val upgraded = runCatching { fetchFromRemoteProviders(song) }.getOrNull()
                    if (upgraded != null && upgraded.isValid() && lyricsQualityTier(upgraded) > TIER_PLAIN) {
                        Log.d(TAG, "===== UPGRADED STORED STATIC LYRICS TO SYNCED (${upgraded.provider}) =====")
                        lyricsCache.put(cacheKey, upgraded)
                        saveLocalLyricsJson(song, upgraded)
                        return@withContext upgraded
                    }
                    lyricsBackoff.markFailed("sync_upgrade:${song.id}", LyricsProviderBackoff.TTL_NOT_FOUND_MS)
                }
                lyricsCache.put(cacheKey, storedLyrics)
                Log.d(TAG, "===== RETURNING STORED LYRICS WITHOUT REMOTE FETCH =====")
                return@withContext storedLyrics
            }
        }

        // Define source fetchers (matching Rhythm pattern)
        val fetchFromLocal: suspend () -> Lyrics? = {
            findLocalLyricsFile(song)
        }

        val fetchFromEmbedded: suspend () -> Lyrics? = {
            loadEmbeddedLyricsFromMetadata(song)
        }

        val fetchFromAPI: suspend () -> Lyrics? = {
            fetchLyricsFromAPI(song, forceRefresh)
        }

        // Try sources in order based on preference, with fallback (matching Rhythm)
        val sourceFetchers = when (sourcePreference) {
            LyricsSourcePreference.API_FIRST -> listOf(fetchFromAPI, fetchFromEmbedded, fetchFromLocal)
            LyricsSourcePreference.EMBEDDED_FIRST -> listOf(fetchFromEmbedded, fetchFromAPI, fetchFromLocal)
            LyricsSourcePreference.LOCAL_FIRST -> listOf(fetchFromLocal, fetchFromEmbedded, fetchFromAPI)
        }

        // Try each source in order until we find lyrics (early return on success)
        for ((index, fetcher) in sourceFetchers.withIndex()) {
            try {
                var lyrics = fetcher()
                if (lyrics != null && lyrics.isValid()) {
                    val sourceName = when (index) {
                        0 -> when (sourcePreference) {
                            LyricsSourcePreference.API_FIRST -> "API"
                            LyricsSourcePreference.EMBEDDED_FIRST -> "Embedded"
                            LyricsSourcePreference.LOCAL_FIRST -> "Local"
                        }
                        1 -> when (sourcePreference) {
                            LyricsSourcePreference.API_FIRST -> "Embedded"
                            LyricsSourcePreference.EMBEDDED_FIRST -> "API"
                            LyricsSourcePreference.LOCAL_FIRST -> "Embedded"
                        }
                        else -> when (sourcePreference) {
                            LyricsSourcePreference.API_FIRST -> "Local"
                            LyricsSourcePreference.EMBEDDED_FIRST -> "Local"
                            LyricsSourcePreference.LOCAL_FIRST -> "API"
                        }
                    }
                    Log.d(TAG, "Found lyrics from $sourceName for: ${song.displayArtist} - ${song.title}")
                    if (lyrics.provider == null) {
                        lyrics = lyrics.copy(
                            provider = when (sourceName) {
                                "Local" -> PROVIDER_LOCAL_FILE
                                "Embedded" -> PROVIDER_SONG_FILE
                                else -> null
                            }
                        )
                    }
                    
                    // Cache the result
                    lyricsCache.put(cacheKey, lyrics)
                    
                    // Save to JSON disk cache if from API
                    if (sourceName == "API") {
                        saveLocalLyricsJson(song, lyrics)
                    }
                    
                    return@withContext lyrics
                }
            } catch (e: Exception) {
                Log.w(TAG, "Error fetching from source ${index + 1}: ${e.message}")
                // Continue to next source
            }
        }

        // No lyrics found from any source
        Log.d(TAG, "No lyrics found from any source for: ${song.displayArtist} - ${song.title}")
        return@withContext null
    }

    override suspend fun getStoredLyrics(song: Song): Pair<Lyrics, String>? = withContext(Dispatchers.IO) {
        val cacheKey = generateCacheKey(song.id)
        loadStoredLyrics(song, cacheKey, includeMemoryCache = true)?.also { stored ->
            lyricsCache.put(cacheKey, stored.first)
        }
    }

    /**
     * Fetches lyrics from LRCLIB API with rate limiting (matching Rhythm)
     */
    private suspend fun fetchLyricsFromAPI(song: Song, forceRefresh: Boolean = false): Lyrics? = withContext(Dispatchers.IO) {
        val isNetease = isNeteaseSong(song)

        if (isNetease) {
            val amlLyrics = fetchFromAmlldb(song)
            if (amlLyrics != null) {
                Log.d(TAG, "===== LOADED WORD-BY-WORD LYRICS FROM AMLLDB =====")
                return@withContext amlLyrics.copy(provider = amlLyrics.provider ?: "AMLL TTML (NetEase)")
            }
            Log.d(TAG, "AMLLDB unavailable for Netease song, falling back to cache/LRCLIB")
        }

        // Check JSON disk cache first unless force refresh is requested (matching Rhythm)
        if (!forceRefresh) {
            val cachedJson = loadLocalLyricsJson(song)
            if (cachedJson != null) {
                Log.d(TAG, "===== LOADED LYRICS FROM JSON DISK CACHE =====")
                return@withContext cachedJson.copy(
                    provider = cachedJson.provider ?: readLyricsJsonCache(song)?.provider ?: PROVIDER_LRCLIB
                )
            }
        }

        return@withContext fetchFromRemoteProviders(song)
    }

    /**
     * Quality tier of a result: word-by-word synced beats line-synced, which beats plain text.
     * The best tier always wins; inside a tier the provider order below decides.
     */
    private fun lyricsQualityTier(lyrics: Lyrics?): Int = when {
        lyrics == null -> 0
        lyrics.synced?.any { !it.words.isNullOrEmpty() } == true -> TIER_WORD_SYNCED
        !lyrics.synced.isNullOrEmpty() -> TIER_LINE_SYNCED
        !lyrics.plain.isNullOrEmpty() -> TIER_PLAIN
        else -> 0
    }

    /**
     * Asks online lyrics sources concurrently and keeps the best result.
     *
     * Ranking: quality tier first (word-by-word > line-synced > plain), then the user's
     * configured [OnlineLyricsProvider] order. Results are taken in that order, and the first
     * word-by-word match returns immediately so a fast top source never waits for slower ones.
     * YouTube Music is only queried lazily if no earlier provider returned a match.
     */
    private suspend fun fetchFromRemoteProviders(song: Song): Lyrics? = coroutineScope {
        fun extra(block: suspend () -> ProviderLyrics?) = async {
            kotlinx.coroutines.withTimeoutOrNull(EXTRA_PROVIDER_TIMEOUT_MS) {
                runCatching { block() }.getOrNull()
            }
        }
        val providers = OnlineLyricsProvider.parseOrder(onlineLyricsOrder.first())
        val jobs = mutableMapOf<OnlineLyricsProvider, kotlinx.coroutines.Deferred<ProviderLyrics?>>()
        for (provider in providers) {
            when (provider) {
                OnlineLyricsProvider.BETTER_LYRICS -> jobs[provider] = extra { fetchFromBetterLyrics(song) }
                OnlineLyricsProvider.SPOTIFY -> jobs[provider] = extra { fetchFromSpotify(song) }
                OnlineLyricsProvider.LRCLIB -> jobs[provider] = async {
                    fetchFromLrcLib(song)?.let {
                        ProviderLyrics(raw = "", lyrics = it, providerName = PROVIDER_LRCLIB, alreadySaved = true)
                    }
                }
                OnlineLyricsProvider.LRC_RED -> jobs[provider] = extra {
                    lrcRed(providerTitle(song), providerArtist(song), song)?.let {
                        ProviderLyrics(it.rawLyrics, it.lyrics, LRC_RED)
                    }
                }
                OnlineLyricsProvider.NETEASE -> jobs[provider] = extra { fetchFromNetease(song) }
                OnlineLyricsProvider.KUGOU -> jobs[provider] = extra { fetchFromKugou(song) }
                OnlineLyricsProvider.MORNYE -> jobs[provider] = extra {
                    mornyeLyrics(providerTitle(song), providerArtist(song), song)?.let {
                        ProviderLyrics(it.rawLyrics, it.lyrics, ZarzLyrics.NAME)
                    }
                }
                OnlineLyricsProvider.YOUTUBE_MUSIC -> Unit
            }
        }
        val lrcLibJob = jobs[OnlineLyricsProvider.LRCLIB]

        var best: ProviderLyrics? = null
        for (provider in providers) {
            val found = if (provider == OnlineLyricsProvider.YOUTUBE_MUSIC) {
                if (best != null) continue
                kotlinx.coroutines.withTimeoutOrNull(EXTRA_PROVIDER_TIMEOUT_MS) {
                    runCatching { fetchFromYouTubeMusic(song) }.getOrNull()
                }
            } else {
                jobs[provider]?.await()
            } ?: continue
            if (lyricsQualityTier(found.lyrics) > lyricsQualityTier(best?.lyrics)) best = found
            if (lyricsQualityTier(best?.lyrics) == TIER_WORD_SYNCED) break
        }
        // A word-by-word winner from another source usually has no instrumental breaks, while
        // LRCLIB often marks them with empty lines. Wait a little for LRCLIB and borrow its
        // breaks, so the gap dots and blur come from real timings instead of a guess.
        val wordWinner = best
        if (wordWinner != null && !wordWinner.alreadySaved &&
            lyricsQualityTier(wordWinner.lyrics) == TIER_WORD_SYNCED &&
            wordWinner.lyrics.synced?.none { it.line.isBlank() } == true &&
            lrcLibJob != null
        ) {
            val lrcLibLyrics = kotlinx.coroutines.withTimeoutOrNull(EXTRA_PROVIDER_TIMEOUT_MS) { lrcLibJob.await() }
                ?.takeIf { it.providerName == PROVIDER_LRCLIB }?.lyrics
            best = mergeInstrumentalBreaks(wordWinner, lrcLibLyrics)
        }
        // Stop the rest; let LRCLIB finish cancelling so its own save cannot land after ours.
        jobs.values.forEach { it.cancel() }
        lrcLibJob?.join()
        val winner = best ?: return@coroutineScope null
        if (winner.alreadySaved) {
            Log.d(TAG, "Lyrics chosen from ${winner.providerName} (tier ${lyricsQualityTier(winner.lyrics)})")
            winner.lyrics.copy(provider = winner.providerName)
        } else {
            saveProviderLyrics(song, winner)
        }
    }

    /**
     * Adds the instrumental breaks (empty timed lines) of [breakSource] to [wordLyrics].
     * The two sources' timings differ a little, so a break is only taken where the word lyrics
     * themselves have a long enough silence, and it never starts before the previous line is sung.
     */
    private fun mergeInstrumentalBreaks(wordLyrics: ProviderLyrics, breakSource: Lyrics?): ProviderLyrics {
        val lines = wordLyrics.lyrics.synced ?: return wordLyrics
        val breaks = breakSource?.synced.orEmpty().filter { it.line.isBlank() }.map { it.time.toLong() }
        if (lines.isEmpty() || breaks.isEmpty()) return wordLyrics

        val taken = lines.mapTo(HashSet()) { it.time }
        val added = ArrayList<Int>()
        for (i in lines.indices) {
            val gapStart = if (i == 0) 0L else sungEndMs(lines[i - 1])
            val gapEnd = lines[i].time.toLong()
            if (gapEnd - gapStart < BREAK_MIN_GAP_MS) continue
            val hit = breaks.firstOrNull { it in (gapStart - BREAK_MATCH_SLACK_MS)..(gapEnd - BREAK_MIN_GAP_MS) }
                ?: continue
            var time = maxOf(hit, gapStart).toInt()
            while (time in taken) time++ // same time as a lyric would read as a translation line
            taken += time
            added += time
        }
        if (added.isEmpty()) return wordLyrics

        val merged = wordLyrics.lyrics.copy(
            synced = (lines + added.map { SyncedLine(time = it, line = "") }).sortedBy { it.time }
        )
        // Keep the breaks in the stored text too, but only if it still parses the same way.
        val mergedRaw = wordLyrics.raw.trimEnd() + "\n" + added.joinToString("\n") { "[${lrcTimestamp(it)}]" }
        val reparsedBreaks = runCatching {
            LyricsUtils.parseLyrics(mergedRaw).synced?.count { it.line.isBlank() }
        }.getOrNull()
        val raw = if (reparsedBreaks == added.size) mergedRaw else wordLyrics.raw
        Log.d(TAG, "Added ${added.size} instrumental breaks from LRCLIB to ${wordLyrics.providerName} lyrics")
        return ProviderLyrics(raw, merged, "${wordLyrics.providerName} & $PROVIDER_LRCLIB")
    }

    /** When a line's singing has ended: its last word plus a short hold, else a length guess. */
    private fun sungEndMs(line: SyncedLine): Long {
        val lastWord = line.words?.lastOrNull()
        if (lastWord != null) return lastWord.time.toLong() + BREAK_LAST_WORD_MS
        return line.time.toLong() + (line.line.length * 110L).coerceIn(2_500L, 8_000L)
    }

    private fun lrcTimestamp(ms: Int): String {
        val minutes = ms / 60_000
        val seconds = (ms % 60_000) / 1_000
        val hundredths = (ms % 1_000) / 10
        return String.format(java.util.Locale.US, "%02d:%02d.%02d", minutes, seconds, hundredths)
    }

    private class ProviderLyrics(
        val raw: String,
        val lyrics: Lyrics,
        val providerName: String,
        val alreadySaved: Boolean = false
    )

    private suspend fun saveProviderLyrics(song: Song, found: ProviderLyrics): Lyrics {
        Log.d(TAG, "Lyrics found on ${found.providerName} (synced=${!found.lyrics.synced.isNullOrEmpty()})")
        runCatching {
            lyricsDao.insert(
                com.unshoo.pixelmusic.data.database.LyricsEntity(
                    songId = com.unshoo.pixelmusic.utils.YouTubeIdUtils.safeSongIdToLong(song.id),
                    content = found.raw,
                    isSynced = !found.lyrics.synced.isNullOrEmpty(),
                    source = "$REMOTE_SOURCE_PREFIX${found.providerName}"
                )
            )
        }.onFailure { Log.w(TAG, "Saving ${found.providerName} lyrics failed: ${it.message}") }
        return found.lyrics.copy(provider = found.providerName)
    }

    private fun providerTitle(song: Song): String =
        song.title.trim().replace(Regex("\\(.*?\\)|\\[.*?]"), "")
            .split(" feat.", " ft.", " featuring").first().trim()

    private fun providerArtist(song: Song): String =
        song.displayArtist.trim().replace(Regex("\\(.*?\\)"), "")
            .split(",", "&", " feat.", " ft.", " featuring", " x ").first().trim()

    private fun httpGet(url: String, referer: String? = null, timeoutMs: Long? = null): String? {
        val request = Request.Builder().url(url).get()
            .header("User-Agent", "Mozilla/5.0 (Android) PixelMusic")
            .apply { if (referer != null) header("Referer", referer) }
            .build()
        val call = okHttpClient.newCall(request)
        if (timeoutMs != null) call.timeout().timeout(timeoutMs, java.util.concurrent.TimeUnit.MILLISECONDS)
        return call.execute().use { response ->
            if (response.isSuccessful) response.body.string() else null
        }
    }

    /**
     * [httpGet] for providers with a negative cache: skips the request while [backoffKey] is in a
     * failure window, and records definitive HTTP failures (401/403/404/429/5xx) for it. Network
     * exceptions propagate unchanged and are not cached.
     */
    private fun httpGetWithBackoff(backoffKey: String, url: String, referer: String? = null): String? {
        if (lyricsBackoff.isSuppressed(backoffKey)) return null
        val request = Request.Builder().url(url).get()
            .header("User-Agent", "Mozilla/5.0 (Android) PixelMusic")
            .apply { if (referer != null) header("Referer", referer) }
            .build()
        return okHttpClient.newCall(request).execute().use { response ->
            if (response.isSuccessful) {
                lyricsBackoff.markSucceeded(backoffKey)
                response.body.string()
            } else {
                LyricsProviderBackoff.ttlForHttpStatus(response.code)?.let {
                    lyricsBackoff.markFailed(backoffKey, it)
                }
                null
            }
        }
    }

    private fun enc(value: String): String = java.net.URLEncoder.encode(value, "UTF-8")

    /**
     * Artist check for providers that search by title: a common title ("Guess It's Love") has
     * many songs of about the same length, so a candidate must share an artist with the song.
     * An unknown song artist accepts anything; a candidate without an artist does not.
     */
    private fun providerArtistMatches(song: Song, candidateArtist: String): Boolean {
        val songArtists = buildList {
            add(song.displayArtist)
            add(song.artist)
            addAll(song.artists.map { it.name })
        }.map { it.replace(Regex("""(?i)\s*-\s*topic$"""), "").trim() }.filter { it.isNotBlank() }.distinct()
        if (songArtists.isEmpty() || songArtists.all(::isUnknownArtist)) return true
        if (candidateArtist.isBlank()) return false
        return songArtists.any { artistMatchScore(it, candidateArtist) != null }
    }

    /** Duration check shared by the extra providers: within 3% or 4 s of the song. */
    private fun durationMatches(song: Song, candidateMs: Long): Boolean {
        if (song.duration <= 0L || candidateMs <= 0L) return true
        val tolerance = maxOf(4_000L, song.duration * 3 / 100)
        return abs(song.duration - candidateMs) <= tolerance
    }

    private fun parsedProviderLyrics(raw: String?, providerName: String): ProviderLyrics? {
        if (raw.isNullOrBlank()) return null
        val parsed = LyricsUtils.parseLyrics(raw).copy(areFromRemote = true)
        return if (parsed.isValid()) ProviderLyrics(raw, parsed, providerName) else null
    }

    private suspend fun fetchFromSpotify(song: Song): ProviderLyrics? {
        val repo = spotifyAccountRepository ?: return null
        val raw = repo.fetchLyrics(
            title = providerTitle(song),
            artist = providerArtist(song),
            durationMs = song.duration,
        ) ?: return null
        return parsedProviderLyrics(raw, "Spotify")
    }

    /** BetterLyrics: Apple Music TTML with word timings, converted to word-tagged LRC. */
    private fun fetchFromBetterLyrics(song: Song): ProviderLyrics? {
        val title = providerTitle(song).ifBlank { return null }
        val artist = providerArtist(song)
        val durationParam = if (song.duration > 0L) "&d=${song.duration / 1000}" else ""
        val body = httpGetWithBackoff("betterlyrics", "$BETTER_LYRICS_URL?s=${enc(title)}&a=${enc(artist)}$durationParam") ?: return null
        val ttml = runCatching { org.json.JSONObject(body).optString("ttml") }.getOrNull()
        if (ttml.isNullOrBlank()) return null
        return parsedProviderLyrics(convertAmlTtmlToLrc(ttml), "BetterLyrics")
    }

    /** KuGou: search candidates by "artist - title" and duration, download base64 LRC. */
    private fun fetchFromKugou(song: Song): ProviderLyrics? {
        val title = providerTitle(song).ifBlank { return null }
        val artist = providerArtist(song)
        val keyword = enc(if (artist.isBlank()) title else "$artist - $title")
        val durationParam = if (song.duration > 0L) "&duration=${song.duration}" else ""
        val search = httpGet("$KUGOU_BASE_URL/search?ver=1&man=yes&client=mobi&keyword=$keyword$durationParam&hash=")
            ?: return null
        val candidates = org.json.JSONObject(search).optJSONArray("candidates") ?: return null
        val normalizedTitle = normalizeForMatch(title)
        for (i in 0 until minOf(candidates.length(), 5)) {
            val candidate = candidates.getJSONObject(i)
            if (!durationMatches(song, candidate.optLong("duration"))) continue
            if (!providerArtistMatches(song, candidate.optString("singer"))) continue
            val candidateTitle = normalizeForMatch(candidate.optString("song"))
            if (normalizedTitle.isNotBlank() && candidateTitle.isNotBlank() &&
                !candidateTitle.contains(normalizedTitle) && !normalizedTitle.contains(candidateTitle)
            ) continue
            val id = candidate.optString("id")
            val accessKey = candidate.optString("accesskey")
            if (id.isBlank() || accessKey.isBlank()) continue
            val download = httpGet(
                "$KUGOU_BASE_URL/download?ver=1&client=pc&id=$id&accesskey=$accessKey&fmt=lrc&charset=utf8"
            ) ?: continue
            val content = org.json.JSONObject(download).optString("content")
            if (content.isBlank()) continue
            val lrc = runCatching {
                String(android.util.Base64.decode(content, android.util.Base64.DEFAULT), Charsets.UTF_8)
            }.getOrNull() ?: continue
            parsedProviderLyrics(stripProviderCreditLines(lrc, title), "KuGou")?.let { return it }
        }
        return null
    }

    /** NetEase Cloud Music: public search + LRC endpoint. */
    private fun fetchFromNetease(song: Song): ProviderLyrics? {
        val title = providerTitle(song).ifBlank { return null }
        val artist = providerArtist(song)
        val query = enc("$title $artist".trim())
        val search = httpGet("$NETEASE_BASE_URL/search/get?s=$query&type=1&limit=5", NETEASE_REFERER) ?: return null
        val songs = org.json.JSONObject(search).optJSONObject("result")?.optJSONArray("songs") ?: return null
        val normalizedTitle = normalizeForMatch(title)
        for (i in 0 until songs.length()) {
            val candidate = songs.getJSONObject(i)
            if (!durationMatches(song, candidate.optLong("duration"))) continue
            val candidateArtists = candidate.optJSONArray("artists")?.let { artists ->
                (0 until artists.length()).mapNotNull { artists.optJSONObject(it)?.optString("name") }
            }.orEmpty().joinToString(", ")
            if (!providerArtistMatches(song, candidateArtists)) continue
            val candidateTitle = normalizeForMatch(candidate.optString("name"))
            if (normalizedTitle.isNotBlank() && candidateTitle.isNotBlank() &&
                !candidateTitle.contains(normalizedTitle) && !normalizedTitle.contains(candidateTitle)
            ) continue
            val id = candidate.optLong("id").takeIf { it > 0L } ?: continue
            // AMLL TTML database: word-by-word lyrics keyed by the NetEase id, when it has the song.
            val amlTtml = runCatching { httpGetWithBackoff("amlldb:$id", "$AMLLDB_NCM_LYRICS_BASE_URL$id") }.getOrNull()
            if (!amlTtml.isNullOrBlank() && !amlTtml.contains("歌词不存在")) {
                convertAmlTtmlToLrc(amlTtml)
                    ?.let { parsedProviderLyrics(it, "AMLL TTML (NetEase)") }
                    ?.let { return it }
            }
            val lyricBody = httpGet("$NETEASE_BASE_URL/song/lyric?id=$id&lv=1&tv=-1", NETEASE_REFERER) ?: continue
            val lrc = org.json.JSONObject(lyricBody).optJSONObject("lrc")?.optString("lyric")
            parsedProviderLyrics(lrc?.let { stripProviderCreditLines(it, title) }, "NetEase")?.let { return it }
        }
        return null
    }

    /** YouTube Music's own lyrics tab (plain text) for songs with a YouTube id. */
    private suspend fun fetchFromYouTubeMusic(song: Song): ProviderLyrics? {
        val videoId = song.youtubeId?.takeIf { it.isNotBlank() }
            ?: song.id.takeIf { it.startsWith("youtube_") }?.removePrefix("youtube_")
            ?: return null
        val next = unshoo.ianshulyadav.pixelmusic.innertube.YouTube.next(
            unshoo.ianshulyadav.pixelmusic.innertube.models.WatchEndpoint(videoId = videoId)
        ).getOrNull() ?: return null
        val endpoint = next.lyricsEndpoint ?: return null
        val text = unshoo.ianshulyadav.pixelmusic.innertube.YouTube.lyrics(endpoint).getOrNull()
        return parsedProviderLyrics(text, "YouTube Music")
    }

    /** Drops credit lines ("作词 : …", "Title - Artist") that Chinese sources put at the start. */
    private fun stripProviderCreditLines(lrc: String, title: String): String {
        val creditRegex = Regex("^\\[[0-9:.]+](\\s*(作词|作曲|编曲|制作人|词|曲|Lyrics by|Composed by)\\s*[:：].*)$")
        val normalizedTitle = normalizeForMatch(title)
        return lrc.lines().filterNot { line ->
            val trimmed = line.trim()
            creditRegex.matches(trimmed) ||
                (trimmed.startsWith("[00:00") && trimmed.contains(" - ") &&
                    normalizeForMatch(trimmed.substringAfter("]")).contains(normalizedTitle))
        }.joinToString("\n")
    }

    /** LRCLIB search with several query strategies; saves the match it returns. */
    private suspend fun fetchFromLrcLib(song: Song): Lyrics? = withContext(Dispatchers.IO) {
        try {
            val cleanArtist = song.displayArtist.trim().replace(Regex("\\(.*?\\)"), "").trim()
            val cleanTitle = song.title.trim().replace(Regex("\\(.*?\\)"), "").trim()
            val simplifiedArtist = cleanArtist.split(" feat.", " ft.", " featuring").first().trim()
            val simplifiedTitle = cleanTitle.split(" feat.", " ft.", " featuring").first().trim()
            val primaryArtist = providerArtist(song)
            val useSimplifiedStrategy =
                simplifiedArtist != cleanArtist || simplifiedTitle != cleanTitle
            val usePrimaryArtistStrategy =
                primaryArtist.isNotBlank() && primaryArtist != cleanArtist && primaryArtist != simplifiedArtist

            val searchStrategies = buildList {
                add(
                    RemoteSearchStrategy("track+artist") {
                        lrcLibApiService.searchLyrics(trackName = cleanTitle, artistName = cleanArtist)
                    }
                )
                add(
                    RemoteSearchStrategy("combined_query") {
                        lrcLibApiService.searchLyrics(query = "$cleanArtist $cleanTitle")
                    }
                )
                if (useSimplifiedStrategy) {
                    add(
                        RemoteSearchStrategy("simplified_track+artist") {
                            lrcLibApiService.searchLyrics(trackName = simplifiedTitle, artistName = simplifiedArtist)
                        }
                    )
                }
                if (usePrimaryArtistStrategy) {
                    add(
                        RemoteSearchStrategy("primary_track+artist") {
                            lrcLibApiService.searchLyrics(trackName = simplifiedTitle, artistName = primaryArtist)
                        }
                    )
                    add(
                        RemoteSearchStrategy("primary_combined_query") {
                            lrcLibApiService.searchLyrics(query = "$simplifiedTitle $primaryArtist")
                        }
                    )
                }
                
                // Smart title cleanup strategy (removes leading digits/spaces and truncates at -, (, ))
                val smartTitle = cleanTitleSmart(cleanTitle)
                if (smartTitle != cleanTitle && smartTitle.isNotBlank()) {
                    Log.d(TAG, "Adding smart search strategy for: '$smartTitle' (orig: '$cleanTitle')")
                    add(RemoteSearchStrategy("smart_track_only") {
                        lrcLibApiService.searchLyrics(trackName = smartTitle)
                    })
                }
            }

            var results = runStrategies(searchStrategies)

            // Strategy 4: Aggressive fallback - remove artist and trim title at separators
            if (results.isEmpty()) {
                 val separators = charArrayOf('-', ',', '(', ')', '$', '#', ':', '%')
                 val index = cleanTitle.indexOfAny(separators)
                 if (index != -1) {
                     val superCleanTitle = cleanTitle.substring(0, index).trim()
                     if (superCleanTitle.isNotEmpty()) {
                          Log.d(TAG, "Strategy 4: Searching with super simplified title: '$superCleanTitle' (no artist)")
                          val fallbackResults = runCatching {
                                lrclibGate.request {
                                    lrcLibApiService.searchLyrics(trackName = superCleanTitle)
                                }
                          }.getOrNull()
                          if (!fallbackResults.isNullOrEmpty()) {
                              results = fallbackResults.toList()
                          }
                     }
                 }
            }

            if (results.isEmpty()) {
                Log.d(TAG, "No results from LRCLIB API")
                return@withContext null
            }

            val bestMatch = rankRemoteLyricsMatches(
                song = song,
                responses = results,
                mode = RemoteLyricsMatchMode.AUTOMATIC
            ).firstOrNull()?.response

            if (bestMatch != null) {
                val useSynced = hasSyncedLyrics(bestMatch)
                val rawLyrics = if (useSynced) bestMatch.syncedLyrics else bestMatch.plainLyrics ?: bestMatch.syncedLyrics
                if (!rawLyrics.isNullOrBlank()) {
                    val parsedLyrics = LyricsUtils.parseLyrics(rawLyrics).copy(areFromRemote = true)
                    if (parsedLyrics.isValid()) {
                        Log.d(TAG, "LRCLIB lyrics found - Synced: $useSynced, Plain: ${!bestMatch.plainLyrics.isNullOrBlank()}")
                        
                        // Save to database
                        lyricsDao.insert(
                            com.unshoo.pixelmusic.data.database.LyricsEntity(
                                songId = com.unshoo.pixelmusic.utils.YouTubeIdUtils.safeSongIdToLong(song.id),
                                content = rawLyrics,
                                isSynced = useSynced,
                                source = "$REMOTE_SOURCE_PREFIX$PROVIDER_LRCLIB"
                            )
                        )
                        
                        return@withContext parsedLyrics.copy(provider = PROVIDER_LRCLIB)
                    }
                }
            }

            return@withContext null
        } catch (e: Exception) {
            Log.e(TAG, "LRCLIB lyrics fetch failed: ${e.message}", e)
            return@withContext null
        }
    }

    private fun hasLyrics(response: LrcLibResponse): Boolean =
        !response.plainLyrics.isNullOrBlank() || !response.syncedLyrics.isNullOrBlank()

    private fun hasSyncedLyrics(response: LrcLibResponse): Boolean {
        val synced = response.syncedLyrics?.trim().orEmpty()
        if (synced.isBlank()) return false
        val timestamps = Regex("""\[(\d{1,2}:\d{2}(?:[.:]\d{1,3})?)]""")
            .findAll(synced)
            .map { it.groupValues[1] }
            .toList()
        if (timestamps.size >= 2 && timestamps.all { it == "00:00.00" || it == "00:00.000" || it == "00:00" }) {
            return false
        }
        return true
    }

    private fun rankRemoteLyricsMatches(
        song: Song,
        responses: List<LrcLibResponse>,
        mode: RemoteLyricsMatchMode
    ): List<RemoteLyricsMatch> {
        val songDurationSeconds = song.duration / 1000.0
        if (songDurationSeconds <= 0.0) return emptyList()

        return responses
            .mapNotNull { response ->
                val score = remoteLyricsMatchScore(
                    song = song,
                    response = response,
                    mode = mode,
                    songDurationSeconds = songDurationSeconds
                ) ?: return@mapNotNull null
                RemoteLyricsMatch(response, score)
            }
            .sortedWith(
                compareByDescending<RemoteLyricsMatch> { hasSyncedLyrics(it.response) }
                    .thenByDescending { it.score }
                    .thenBy { abs(it.response.duration - songDurationSeconds) }
            )
    }

    private fun remoteLyricsMatchScore(
        song: Song,
        response: LrcLibResponse,
        mode: RemoteLyricsMatchMode,
        songDurationSeconds: Double
    ): Int? {
        if (!hasLyrics(response) || response.duration <= 0.0) return null
        if (!variantDescriptorsCompatible(song, response)) return null

        val hasSynced = hasSyncedLyrics(response)
        val durationTolerance = remoteDurationToleranceSeconds(songDurationSeconds, hasSynced, mode)
        val durationDiff = abs(response.duration - songDurationSeconds)
        if (durationDiff > durationTolerance) return null

        val titleScore = titleMatchScore(song.title, response.name, mode) ?: return null
        val artistScore = artistMatchScore(song.displayArtist, response.artistName)
        if (!isUnknownArtist(song.displayArtist) && artistScore == null) return null

        val durationScore = (durationTolerance - durationDiff).coerceAtLeast(0.0).toInt()
        val syncedScore = if (hasSynced) 10 else 0
        return titleScore + (artistScore ?: 0) + durationScore + syncedScore
    }

    private fun remoteDurationToleranceSeconds(
        songDurationSeconds: Double,
        hasSyncedLyrics: Boolean,
        mode: RemoteLyricsMatchMode
    ): Double {
        return when (mode) {
            RemoteLyricsMatchMode.AUTOMATIC -> {
                if (hasSyncedLyrics) {
                    (songDurationSeconds * 0.02).coerceIn(5.0, 8.0)
                } else {
                    (songDurationSeconds * 0.04).coerceIn(8.0, 15.0)
                }
            }
            RemoteLyricsMatchMode.CANDIDATE -> 15.0
        }
    }

    private fun titleMatchScore(songTitle: String, responseTitle: String, mode: RemoteLyricsMatchMode): Int? {
        val songBase = baseTitleForMatching(songTitle)
        val responseBase = baseTitleForMatching(responseTitle)
        if (songBase.isBlank() || responseBase.isBlank()) return null

        if (songBase == responseBase) return 70

        val songTokens = matchTokens(songBase)
        val responseTokens = matchTokens(responseBase)
        if (songTokens.isEmpty() || responseTokens.isEmpty()) return null

        if (songTokens.size == 1 || responseTokens.size == 1) {
            return if (songTokens == responseTokens) 60 else null
        }

        if (containsWholePhrase(responseBase, songBase) || containsWholePhrase(songBase, responseBase)) {
            return if (mode == RemoteLyricsMatchMode.AUTOMATIC) 58 else 54
        }

        val overlap = songTokens.intersect(responseTokens).size
        val songCoverage = overlap.toDouble() / songTokens.size
        val responseCoverage = overlap.toDouble() / responseTokens.size
        val requiredSongCoverage = if (mode == RemoteLyricsMatchMode.AUTOMATIC) 0.85 else 0.75
        val requiredResponseCoverage = if (mode == RemoteLyricsMatchMode.AUTOMATIC) 0.70 else 0.55

        return if (songCoverage >= requiredSongCoverage && responseCoverage >= requiredResponseCoverage) {
            45
        } else {
            null
        }
    }

    private fun artistMatchScore(songArtist: String, responseArtist: String): Int? {
        if (isUnknownArtist(songArtist)) return 0

        val songBase = normalizeForMatch(songArtist)
        val responseBase = normalizeForMatch(responseArtist)
        if (songBase.isBlank() || responseBase.isBlank()) return null

        if (songBase == responseBase) return 30
        if (containsWholePhrase(responseBase, songBase) || containsWholePhrase(songBase, responseBase)) {
            return 22
        }

        val songTokens = artistTokens(songBase)
        val responseTokens = artistTokens(responseBase)
        if (songTokens.isEmpty() || responseTokens.isEmpty()) return null

        val overlap = songTokens.intersect(responseTokens).size
        val smallerArtistCoverage = overlap.toDouble() / minOf(songTokens.size, responseTokens.size)
        return if (smallerArtistCoverage >= 0.5) 12 else null
    }

    private fun variantDescriptorsCompatible(song: Song, response: LrcLibResponse): Boolean {
        val songVariants = timingVariantTokens(song.title) + timingVariantTokensFromFileName(song)
        val responseVariants = timingVariantTokens(response.name)

        if (songVariants.isEmpty()) {
            return responseVariants.isEmpty()
        }

        return responseVariants == songVariants
    }

    private fun baseTitleForMatching(title: String): String {
        var base = title.replace(Regex("""^\s*\d{1,3}\s*[\._-]\s+"""), "")

        base = BRACKETED_QUALIFIER_REGEX.replace(base) { match ->
            val qualifier = match.groupValues.getOrNull(1).orEmpty()
            if (shouldDropTitleQualifier(qualifier)) " " else " $qualifier "
        }

        var parts = TITLE_SEPARATOR_REGEX.split(base)
        while (parts.size > 1 && shouldDropTitleQualifier(parts.last())) {
            parts = parts.dropLast(1)
        }

        return normalizeForMatch(parts.joinToString(" "))
    }

    private fun shouldDropTitleQualifier(value: String): Boolean {
        val normalized = normalizeForMatch(value)
        if (normalized.isBlank()) return true
        return FEATURE_QUALIFIER_REGEX.containsMatchIn(value) ||
            timingVariantTokens(value).isNotEmpty() ||
            normalized in TITLE_DROP_QUALIFIERS
    }

    private fun timingVariantTokens(value: String): Set<String> {
        val normalized = normalizeForMatch(value)
        if (normalized.isBlank()) return emptySet()

        val tokens = matchTokens(normalized)
        val variants = tokens
            .filter { it in TIMING_VARIANT_KEYWORDS }
            .toMutableSet()

        if (Regex("""\bmash\s+up\b""").containsMatchIn(normalized)) {
            variants += "mashup"
        }
        if ("versus" in tokens || "vs" in tokens) {
            variants += "mashup"
        }

        return variants
    }

    private fun timingVariantTokensFromFileName(song: Song): Set<String> {
        val fileName = songFileName(song)
        if (fileName.isBlank()) return emptySet()

        val variants = BRACKETED_QUALIFIER_REGEX
            .findAll(fileName)
            .flatMap { match -> timingVariantTokens(match.groupValues.getOrNull(1).orEmpty()) }
            .toMutableSet()

        val titleBase = baseTitleForMatching(song.title)
        if (titleBase.isBlank()) return variants

        TITLE_SEPARATOR_REGEX.split(fileName).forEach { part ->
            val normalizedPart = normalizeForMatch(part)
            if (normalizedPart.startsWith("$titleBase ")) {
                variants += timingVariantTokens(normalizedPart.removePrefix(titleBase).trim())
            }
        }

        return variants
    }

    private fun songFileName(song: Song): String {
        if (song.path.isBlank()) return ""
        return runCatching { File(song.path).nameWithoutExtension }.getOrDefault("")
    }

    private fun artistTokens(normalizedArtist: String): Set<String> =
        matchTokens(normalizedArtist)
            .filterNot { it in ARTIST_CONNECTOR_TOKENS }
            .toSet()

    private fun matchTokens(normalizedValue: String): Set<String> =
        normalizedValue
            .split(' ')
            .filter { it.isNotBlank() }
            .toSet()

    private fun containsWholePhrase(haystack: String, needle: String): Boolean {
        if (needle.isBlank()) return false
        return Regex("""(?:^|\s)${Regex.escape(needle)}(?:\s|$)""").containsMatchIn(haystack)
    }

    private fun normalizeForMatch(value: String): String {
        val withoutDiacritics = Normalizer.normalize(value.lowercase(Locale.ROOT), Normalizer.Form.NFD)
            .replace(Regex("""\p{Mn}+"""), "")

        return withoutDiacritics
            .replace("&", " and ")
            .replace(Regex("""[\u2019'`]"""), "")
            .replace(Regex("""[^\p{L}\p{N}]+"""), " ")
            .trim()
            .replace(Regex("""\s+"""), " ")
    }

    private fun isUnknownArtist(value: String): Boolean =
        normalizeForMatch(value) in UNKNOWN_ARTISTS

    private fun isNeteaseSong(song: Song): Boolean =
        song.neteaseId != null || song.contentUriString.startsWith("netease://")

    private fun resolveNeteaseSongId(song: Song): Long? {
        song.neteaseId?.let { return it }
        if (!song.contentUriString.startsWith("netease://")) return null
        return Uri.parse(song.contentUriString).host?.toLongOrNull()
    }

    private suspend fun fetchFromAmlldb(song: Song): Lyrics? = withContext(Dispatchers.IO) {
        val neteaseSongId = resolveNeteaseSongId(song) ?: return@withContext null
        val backoffKey = "amlldb:$neteaseSongId"
        if (lyricsBackoff.isSuppressed(backoffKey)) return@withContext null
        val request = Request.Builder()
            .url("$AMLLDB_NCM_LYRICS_BASE_URL$neteaseSongId")
            .get()
            .build()

        try {
            val ttml = withNetworkRetry(
                operationName = "amlldb_fetch:$neteaseSongId",
                shouldRetry = { throwable -> throwable is IOException }
            ) {
                okHttpClient.newCall(request).execute().use { response ->
                    when {
                        response.isSuccessful -> {
                            lyricsBackoff.markSucceeded(backoffKey)
                            response.body.string()
                        }
                        response.code.isRetryableHttpStatusCode() ->
                            throw IOException("AMLLDB HTTP ${response.code} for songId=$neteaseSongId")
                        else -> {
                            LyricsProviderBackoff.ttlForHttpStatus(response.code)?.let {
                                lyricsBackoff.markFailed(backoffKey, it)
                            }
                            ""
                        }
                    }
                }
            }

            if (ttml.isBlank() || ttml.contains("歌词不存在")) {
                lyricsBackoff.markFailed(backoffKey, LyricsProviderBackoff.TTL_NOT_FOUND_MS)
                return@withContext null
            }
            val lrc = convertAmlTtmlToLrc(ttml) ?: return@withContext null
            val parsed = LyricsUtils.parseLyrics(lrc)
            if (!parsed.isValid()) return@withContext null
            return@withContext parsed.copy(areFromRemote = true)
        } catch (e: Exception) {
            Log.w(TAG, "AMLLDB fetch failed for $neteaseSongId: ${e.message}")
            return@withContext null
        }
    }

    private fun convertAmlTtmlToLrc(ttml: String): String? {
        val lineRegex = Regex(
            "<p\\b[^>]*\\bbegin=\"([^\"]+)\"[^>]*>(.*?)</p>",
            setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)
        )
        val spanRegex = Regex(
            "<span\\b([^>]*)>(.*?)</span>",
            setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)
        )
        val beginAttrRegex = Regex("\\bbegin=\"([^\"]+)\"")
        val roleAttrRegex = Regex("\\bttm:role=\"([^\"]+)\"")

        val lrcLines = mutableListOf<String>()
        lineRegex.findAll(ttml).forEach { lineMatch ->
            val lineStartMs = parseTtmlTimeToMs(lineMatch.groupValues[1]) ?: return@forEach
            var inner = lineMatch.groupValues[2]
            val markerRegex = Regex("§§TS\\(([^)]+)\\)§§")

            inner = spanRegex.replace(inner) { spanMatch ->
                val attributes = spanMatch.groupValues[1]
                val role = roleAttrRegex.find(attributes)?.groupValues?.getOrNull(1)?.lowercase()
                if (role == "x-roman") {
                    return@replace ""
                }
                val wordStartMs = beginAttrRegex
                    .find(attributes)
                    ?.groupValues
                    ?.getOrNull(1)
                    ?.let(::parseTtmlTimeToMs)
                val text = decodeXmlEntities(spanMatch.groupValues[2])

                if (wordStartMs == null) {
                    // Keep visible text (e.g. translation) but do not inject word timing.
                    return@replace text
                }

                "§§TS(${formatTimestamp(wordStartMs.toInt())})§§$text"
            }

            val withoutXmlTags = decodeXmlEntities(inner.replace(Regex("<[^>]+>"), ""))
            val lrcInlineTagged = markerRegex.replace(withoutXmlTags, "<$1>")
            if (lrcInlineTagged.isBlank()) return@forEach

            lrcLines += "[${formatTimestamp(lineStartMs.toInt())}]$lrcInlineTagged"
        }

        return lrcLines.takeIf { it.isNotEmpty() }?.joinToString("\n")
    }

    private fun parseTtmlTimeToMs(value: String): Long? {
        val raw = value.trim()
        if (raw.isEmpty()) return null

        if (raw.endsWith("s")) {
            val seconds = raw.removeSuffix("s").toDoubleOrNull() ?: return null
            return (seconds * 1000.0).toLong()
        }

        val parts = raw.split(":")
        val secondsPart = parts.lastOrNull()?.toDoubleOrNull() ?: return null
        return when (parts.size) {
            3 -> {
                val hours = parts[0].toLongOrNull() ?: return null
                val minutes = parts[1].toLongOrNull() ?: return null
                (hours * 3_600_000L) + (minutes * 60_000L) + (secondsPart * 1000.0).toLong()
            }
            2 -> {
                val minutes = parts[0].toLongOrNull() ?: return null
                (minutes * 60_000L) + (secondsPart * 1000.0).toLong()
            }
            1 -> (secondsPart * 1000.0).toLong()
            else -> null
        }
    }

    private fun decodeXmlEntities(value: String): String =
        value
            .replace("&amp;", "&")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&quot;", "\"")
            .replace("&apos;", "'")
            .replace("&#39;", "'")

    /**
     * Find local .lrc file next to the music file (matching Rhythm)
     */
    private suspend fun findLocalLyricsFile(song: Song): Lyrics? = withContext(Dispatchers.IO) {
        try {
            val songFile = File(song.path)
            val directory = songFile.parentFile ?: return@withContext null
            val songNameWithoutExt = songFile.nameWithoutExtension

            if (directory.exists()) {
                for (extension in LyricsImportSecurity.supportedFileExtensions()) {
                    val lyricsFile = File(directory, "$songNameWithoutExt.$extension")
                    if (!lyricsFile.exists() || !lyricsFile.canRead()) continue

                    val validated = readValidatedLocalLyrics(lyricsFile)
                    if (validated != null) {
                        Log.d(TAG, "===== FOUND LOCAL LYRICS FILE: ${lyricsFile.name} =====")
                        return@withContext validated.parsedLyrics
                    }
                }

                val cleanArtist = song.displayArtist.replace(Regex("[^a-zA-Z0-9]"), "_")
                val cleanTitle = song.title.replace(Regex("[^a-zA-Z0-9]"), "_")

                for (extension in LyricsImportSecurity.supportedFileExtensions()) {
                    val alternativeLyricsFile = File(directory, "${cleanArtist}_${cleanTitle}.$extension")
                    if (!alternativeLyricsFile.exists() || !alternativeLyricsFile.canRead()) continue

                    val validated = readValidatedLocalLyrics(alternativeLyricsFile)
                    if (validated != null) {
                        Log.d(TAG, "===== FOUND LOCAL LYRICS FILE (alt pattern): ${alternativeLyricsFile.name} =====")
                        return@withContext validated.parsedLyrics
                    }
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error searching for local lyrics file", e)
        }
        return@withContext null
    }

    private fun readValidatedLocalLyrics(file: File): com.unshoo.pixelmusic.utils.ValidatedLyricsImport? {
        return when (val validation = LyricsImportSecurity.validateLocalLyricsFile(file)) {
            is LyricsImportValidationResult.Valid -> validation.value
            is LyricsImportValidationResult.Invalid -> null
        }
    }

    /**
     * Save lyrics to JSON disk cache (matching Rhythm)
     */
    private fun saveLocalLyricsJson(song: Song, lyrics: Lyrics) {
        try {
            val fileName = "${song.id}.json"
            val lyricsDir = File(context.filesDir, "lyrics")
            lyricsDir.mkdirs()

            val wordByWordLyrics = lyrics.synced
                ?.takeIf { lines -> lines.any { !it.words.isNullOrEmpty() } }
                ?.let(::toWordByWordLrc)

            val lyricsData = LyricsData(
                plainLyrics = lyrics.plain?.joinToString("\n"),
                syncedLyrics = lyrics.synced?.joinToString("\n") { "[${formatTimestamp(it.time)}]${it.line}" },
                wordByWordLyrics = wordByWordLyrics,
                provider = lyrics.provider
            )

            val file = File(lyricsDir, fileName)
            val json = gson.toJson(lyricsData)
            file.writeText(json)
            Log.d(TAG, "Saved lyrics to JSON cache: ${file.absolutePath}")
        } catch (e: Exception) {
            Log.e(TAG, "Error saving lyrics to JSON cache: ${e.message}", e)
        }
    }

    /**
     * Load lyrics from JSON disk cache (matching Rhythm)
     */
    private suspend fun loadLocalLyricsJson(song: Song): Lyrics? {
        try {
            val data = readLyricsJsonCache(song) ?: return null
            if (data.hasLyrics()) {
                val rawLyrics = data.wordByWordLyrics ?: data.syncedLyrics ?: data.plainLyrics
                val parsed = LyricsUtils.parseLyrics(rawLyrics)
                if (parsed.isValid()) {
                    val hasWordTimestamps = parsed.synced?.any { !it.words.isNullOrEmpty() } == true
                    if (!hasWordTimestamps && data.wordByWordLyrics.isNullOrBlank()) {
                        // Legacy cache may have flattened word-by-word lines.
                        // Recover richer raw lyrics from DB when available.
                        val persistedContent = song.id.toLongOrNull()
                            ?.let { lyricsDao.getLyrics(it)?.content }
                            ?.takeIf { it.isNotBlank() }
                        if (persistedContent != null) {
                            val recovered = LyricsUtils.parseLyrics(persistedContent)
                            val recoveredHasWords = recovered.synced?.any { !it.words.isNullOrEmpty() } == true
                            if (recovered.isValid() && recoveredHasWords) {
                                saveLocalLyricsJson(song, recovered)
                                return recovered
                            }
                        }

                        if (looksLikeFlattenedWordByWordCache(parsed)) {
                            // Force a remote re-fetch instead of serving degraded cache.
                            return null
                        }
                    }
                    return parsed
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error reading JSON cache: ${e.message}", e)
        }
        return null
    }

    private fun formatTimestamp(timeMs: Int): String {
        val totalSeconds = timeMs / 1000
        val minutes = totalSeconds / 60
        val seconds = totalSeconds % 60
        val hundredths = (timeMs % 1000) / 10
        return String.format("%02d:%02d.%02d", minutes, seconds, hundredths)
    }

    private fun toWordByWordLrc(lines: List<SyncedLine>): String {
        return lines.joinToString("\n") { line ->
            val linePrefix = "[${formatTimestamp(line.time)}]"
            val words = line.words
            if (words.isNullOrEmpty()) {
                linePrefix + line.line
            } else {
                val wordsPart = words.mapIndexed { index, word ->
                    val separator = if (index > 0 && word.startsNewWord) " " else ""
                    "$separator<${formatTimestamp(word.time)}>${word.word}"
                }
                    .joinToString("")
                linePrefix + wordsPart
            }
        }
    }

    private fun looksLikeFlattenedWordByWordCache(lyrics: Lyrics): Boolean {
        val synced = lyrics.synced ?: return false
        var suspiciousLines = 0

        for (line in synced) {
            val text = line.line
            if (text.isBlank() || text.any { it.isWhitespace() }) continue

            val hasLongLatinRun = Regex("[A-Za-z]{10,}").containsMatchIn(text)
            if (hasLongLatinRun) {
                suspiciousLines += 1
                if (suspiciousLines >= 2) return true
            }
        }

        return false
    }

    /**
     * Load embedded lyrics from audio file metadata
     */
    private suspend fun loadEmbeddedLyricsFromMetadata(song: Song): Lyrics? = withContext(Dispatchers.IO) {
        // Skip embedded lyrics for Telegram / YouTube / pending Spotify / streaming songs (not local file/content)
        if (song.contentUriString.startsWith("telegram://") ||
            song.contentUriString.startsWith("youtube://") ||
            song.contentUriString.startsWith("spotify_pending://") ||
            song.contentUriString.startsWith("http://") ||
            song.contentUriString.startsWith("https://") ||
            song.contentUriString.isEmpty()) {
            return@withContext null
        }

        // Then try to read from file metadata
        return@withContext try {
            val uri = song.contentUriString.toUri()
            val tempFile = createTempFileFromUri(uri)
            if (tempFile == null) {
                LogUtils.w(this@LyricsRepositoryImpl, "Could not create temp file from URI: ${song.contentUriString}")
                return@withContext null
            }

            try {
                ParcelFileDescriptor.open(tempFile, ParcelFileDescriptor.MODE_READ_ONLY).use { fd ->
                    val metadata = TagLib.getMetadata(fd.detachFd())
                    val propertyMap = metadata?.propertyMap
                    val lyricsField = propertyMap?.get("LYRICS")?.firstOrNull()
                        ?: propertyMap?.get("UNSYNCEDLYRICS")?.firstOrNull()

                    if (!lyricsField.isNullOrBlank()) {
                        val parsedLyrics = LyricsUtils.parseLyrics(lyricsField)
                        if (parsedLyrics.isValid()) {
                            Log.d(TAG, "===== FOUND EMBEDDED LYRICS =====")
                            parsedLyrics.copy(areFromRemote = false)
                        } else {
                            null
                        }
                    } else {
                        null
                    }
                }
            } finally {
                tempFile.delete()
            }
        } catch (e: Exception) {
            LogUtils.e(this@LyricsRepositoryImpl, e, "Error reading lyrics from file metadata")
            null
        }
    }

    private suspend fun loadStoredLyrics(
        song: Song,
        cacheKey: String,
        includeMemoryCache: Boolean
    ): Pair<Lyrics, String>? = withContext(Dispatchers.IO) {
        song.lyrics
            ?.trim()
            ?.takeIf { it.isNotBlank() }
            ?.let { rawLyrics ->
                parseStoredLyrics(rawLyrics)?.let { return@withContext it to rawLyrics }
            }

        song.id.toLongOrNull()
            ?.let { lyricsDao.getLyrics(it) }
            ?.let { entity ->
                val rawLyrics = entity.content.trim()
                if (rawLyrics.isNotBlank()) {
                    parseStoredLyrics(rawLyrics, lyricsProviderFromSource(entity.source))
                        ?.let { return@withContext it to rawLyrics }
                }
            }

        readLyricsJsonCache(song)
            ?.takeIf { it.hasLyrics() }
            ?.let { data ->
                val rawLyrics = data.wordByWordLyrics ?: data.syncedLyrics ?: data.plainLyrics
                if (!rawLyrics.isNullOrBlank()) {
                    // Older cache files were only written for LRCLIB lyrics.
                    parseStoredLyrics(rawLyrics, data.provider ?: PROVIDER_LRCLIB)
                        ?.let { return@withContext it to rawLyrics }
                }
            }

        if (includeMemoryCache) {
            lyricsCache.get(cacheKey)?.let { cached ->
                lyricsToRawContent(cached)?.let { rawLyrics ->
                    return@withContext cached to rawLyrics
                }
            }
        }

        null
    }

    private suspend fun isRemoteStoredLyrics(song: Song): Boolean = withContext(Dispatchers.IO) {
        if (!song.lyrics.isNullOrBlank()) return@withContext false
        val entity = song.id.toLongOrNull()?.let { lyricsDao.getLyrics(it) }
        if (entity != null && entity.content.isNotBlank()) {
            return@withContext entity.source == "remote" || entity.source?.startsWith(REMOTE_SOURCE_PREFIX) == true
        }
        return@withContext readLyricsJsonCache(song)?.hasLyrics() == true
    }

    private fun parseStoredLyrics(rawLyrics: String, provider: String? = null): Lyrics? {
        val parsedLyrics = LyricsUtils.parseLyrics(rawLyrics)
        return parsedLyrics
            .takeIf { it.isValid() }
            ?.copy(areFromRemote = false, provider = provider)
    }

    /** The provider name saved with stored lyrics ("remote:<provider>"; older rows say "remote"). */
    private fun lyricsProviderFromSource(source: String?): String? = when {
        source == null -> null
        source.startsWith(REMOTE_SOURCE_PREFIX) -> source.removePrefix(REMOTE_SOURCE_PREFIX).ifBlank { null }
        source == "remote" -> PROVIDER_LRCLIB // before other providers existed, online meant LRCLIB
        source == "local_file" -> PROVIDER_LOCAL_FILE
        source == "embedded" -> PROVIDER_SONG_FILE
        source == "manual" -> PROVIDER_MANUAL
        else -> null
    }

    private fun lyricsToRawContent(lyrics: Lyrics): String? {
        val syncedLyrics = lyrics.synced
        if (!syncedLyrics.isNullOrEmpty()) {
            val hasWordTimestamps = syncedLyrics.any { !it.words.isNullOrEmpty() }
            return if (hasWordTimestamps) {
                toWordByWordLrc(syncedLyrics)
            } else {
                syncedLyrics.joinToString("\n") { line ->
                    "[${formatTimestamp(line.time)}]${line.line}"
                }
            }
        }

        return lyrics.plain
            ?.takeIf { it.isNotEmpty() }
            ?.joinToString("\n")
            ?.takeIf { it.isNotBlank() }
    }

    private fun readLyricsJsonCache(song: Song): LyricsData? {
        val fileName = "${song.id}.json"
        val file = File(context.filesDir, "lyrics/$fileName")
        if (!file.exists()) return null

        val json = file.readText()
        return gson.fromJson(json, LyricsData::class.java)
    }

    // ========== Original methods (kept for backward compatibility) ==========

    override suspend fun fetchFromRemote(song: Song): Result<Pair<Lyrics, String>> = withContext(Dispatchers.IO) {
        try {
            LogUtils.d(this@LyricsRepositoryImpl, "Fetching lyrics from remote for: ${song.title}")

            val cacheKey = generateCacheKey(song.id)
            loadStoredLyrics(song, cacheKey, includeMemoryCache = true)?.let { stored ->
                lyricsCache.put(cacheKey, stored.first)
                LogUtils.d(
                    this@LyricsRepositoryImpl,
                    "Skipping remote lyrics fetch because stored lyrics already exist for: ${song.title}"
                )
                return@withContext Result.success(stored)
            }

            // First, try the search API which is more flexible, then pick the best match
            val searchResult = searchRemote(song)
            searchResult.exceptionOrNull()?.let { if (it !is NoLyricsFoundException) return@withContext Result.failure(it) }
            if (searchResult.isSuccess) {
                val (_, results) = searchResult.getOrThrow()
                if (results.isNotEmpty()) {
                    // Pick the first result (already sorted by synced priority)
                    val best = results.first()
                    val rawLyricsToSave = best.rawLyrics

                    lyricsDao.insert(
                         com.unshoo.pixelmusic.data.database.LyricsEntity(
                             songId = com.unshoo.pixelmusic.utils.YouTubeIdUtils.safeSongIdToLong(song.id),
                             content = rawLyricsToSave,
                             isSynced = !best.lyrics.synced.isNullOrEmpty(),
                             source = REMOTE_SOURCE_PREFIX + (best.lyrics.provider ?: PROVIDER_LRCLIB)
                         )
                    )

                    lyricsCache.put(cacheKey, best.lyrics)
                    saveLocalLyricsJson(song, best.lyrics)
                    LogUtils.d(this@LyricsRepositoryImpl, "Fetched and cached remote lyrics for: ${song.title}")

                    return@withContext Result.success(Pair(best.lyrics, rawLyricsToSave))
                }
            }

            // Fallback: Try the exact match API (less likely to succeed, but worth a shot)
            val response = lrclibGate.request {
                lrcLibApiService.getLyrics(
                    trackName = song.title,
                    artistName = song.displayArtist,
                    albumName = song.album,
                    duration = (song.duration / 1000).toInt()
                )
            }

            val exactMatch = response
                ?.let { rankRemoteLyricsMatches(song, listOf(it), RemoteLyricsMatchMode.AUTOMATIC).firstOrNull()?.response }

            if (exactMatch != null) {
                val rawLyricsToSave = exactMatch.syncedLyrics ?: exactMatch.plainLyrics
                    ?: return@withContext Result.failure(NoLyricsFoundException())

                val parsedLyrics = LyricsUtils.parseLyrics(rawLyricsToSave)
                    .copy(areFromRemote = true, provider = PROVIDER_LRCLIB)
                if (!parsedLyrics.isValid()) {
                    return@withContext Result.failure(LyricsException("Parsed lyrics are empty"))
                }

                lyricsDao.insert(
                    com.unshoo.pixelmusic.data.database.LyricsEntity(
                        songId = com.unshoo.pixelmusic.utils.YouTubeIdUtils.safeSongIdToLong(song.id),
                        content = rawLyricsToSave,
                        isSynced = !parsedLyrics.synced.isNullOrEmpty(),
                        source = "$REMOTE_SOURCE_PREFIX$PROVIDER_LRCLIB"
                    )
                )

                lyricsCache.put(cacheKey, parsedLyrics)
                saveLocalLyricsJson(song, parsedLyrics)
                LogUtils.d(this@LyricsRepositoryImpl, "Fetched and cached remote lyrics (exact match) for: ${song.title}")

                Result.success(Pair(parsedLyrics, rawLyricsToSave))
            } else {
                LogUtils.d(this@LyricsRepositoryImpl, "No lyrics found remotely for: ${song.title}")
                Result.failure(NoLyricsFoundException())
            }
        } catch (e: Exception) {
            providerError(e)?.let { return@withContext Result.failure(it) }
            LogUtils.e(this@LyricsRepositoryImpl, e, "Error fetching lyrics from remote")
            when {
                e is HttpException && e.code() == 404 -> Result.failure(NoLyricsFoundException())
                e is SocketTimeoutException -> Result.failure(LyricsException(context.getString(R.string.lyrics_fetch_timeout), e))
                e is UnknownHostException -> Result.failure(LyricsException(context.getString(R.string.lyrics_network_error), e))
                e is IOException -> Result.failure(LyricsException(context.getString(R.string.lyrics_network_error), e))
                e is HttpException -> Result.failure(LyricsException(context.getString(R.string.lyrics_server_error, e.code()), e))
                else -> Result.failure(LyricsException(context.getString(R.string.failed_to_fetch_lyrics_from_remote), e))
            }
        }
    }

    private suspend fun mornyeLyrics(title: String, artist: String?, song: Song?): LyricsSearchResult? =
        withContext(Dispatchers.IO) {
            if (title.isBlank()) return@withContext null
            try {
                val query = enc(listOfNotNull(title, artist).joinToString(" "))
                val lookup = httpGet("https://itunes.apple.com/search?entity=song&limit=12&term=" + query, timeoutMs = 3000L)
                    ?: return@withContext null
                val rows = org.json.JSONObject(lookup).getJSONArray("results")
                val row = (0 until rows.length()).mapNotNull { rows.optJSONObject(it) }.firstOrNull {
                    titleMatchScore(title, it.optString("trackName"), RemoteLyricsMatchMode.AUTOMATIC) != null &&
                        (artist.isNullOrBlank() || artistMatchScore(artist, it.optString("artistName")) != null) &&
                        (song == null || durationMatches(song, it.optLong("trackTimeMillis"))) &&
                        it.optLong("trackId") > 0
                } ?: return@withContext null
                val id = row.getLong("trackId")
                val body = httpGet("https://api.zarz.moe/apple-music/lyrics?id=$id&v=1", timeoutMs = 4500L) ?: return@withContext null
                val raw = ZarzLyrics.parse(org.json.JSONObject(body)) ?: return@withContext null
                val parsed = parsedProviderLyrics(raw, ZarzLyrics.NAME) ?: return@withContext null
                val isSynced = !parsed.lyrics.synced.isNullOrEmpty()
                val record = LrcLibResponse(-1, row.optString("trackName"), row.optString("artistName"),
                    row.optString("collectionName"), row.optLong("trackTimeMillis") / 1000.0,
                    raw.takeUnless { isSynced }, raw.takeIf { isSynced })
                LyricsSearchResult(record, parsed.lyrics.copy(provider = ZarzLyrics.NAME), raw)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                null
            }
        }

    private fun syntheticQuerySong(title: String, artist: String?): Song = Song(
        id = "query:${title.hashCode()}:${artist.orEmpty().hashCode()}",
        title = title,
        artist = artist.orEmpty(),
        artistId = 0L,
        album = "",
        albumId = 0L,
        path = "",
        contentUriString = "",
        albumArtUriString = null,
        duration = 0L,
        lyrics = null,
        mimeType = "",
        bitrate = 0,
        sampleRate = 0,
    )

    private fun ProviderLyrics.toSearchResult(
        title: String,
        artist: String?,
        song: Song?
    ): LyricsSearchResult {
        val isSynced = !lyrics.synced.isNullOrEmpty()
        val record = LrcLibResponse(
            id = -1,
            name = song?.title?.ifBlank { title } ?: title,
            artistName = song?.displayArtist?.ifBlank { artist.orEmpty() } ?: artist.orEmpty(),
            albumName = song?.album.orEmpty(),
            duration = (song?.duration ?: 0L) / 1000.0,
            plainLyrics = raw.takeUnless { isSynced },
            syncedLyrics = raw.takeIf { isSynced }
        )
        return LyricsSearchResult(record, lyrics.copy(provider = providerName), raw)
    }

    private suspend fun safeProviderSearch(
        query: String,
        title: String,
        artist: String?,
        song: Song?,
        block: suspend () -> ProviderLyrics?
    ): Pair<String, List<LyricsSearchResult>>? = try {
        kotlinx.coroutines.withTimeoutOrNull(EXTRA_PROVIDER_TIMEOUT_MS) { block() }
            ?.let { query to listOf(it.toSearchResult(title, artist, song)) }
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        null
    }

    private suspend fun orderedSearch(
        title: String,
        artist: String?,
        song: Song?,
        searchLrcLib: suspend () -> Result<Pair<String, List<LyricsSearchResult>>>
    ): Result<Pair<String, List<LyricsSearchResult>>> {
        var failure: Throwable? = null
        val query = listOfNotNull(title.takeIf { it.isNotBlank() }, artist?.takeIf { it.isNotBlank() })
            .joinToString(" ")
        val targetSong = song ?: syntheticQuerySong(title, artist)
        val order = OnlineLyricsProvider.parseOrder(onlineLyricsOrder.first())
        val match = bestOnlineMatch(
            order = order,
            targetTier = TIER_WORD_SYNCED,
            tier = { (_, results) -> results.maxOfOrNull { lyricsQualityTier(it.lyrics) } ?: 0 },
            skip = { provider, hasMatch -> provider == OnlineLyricsProvider.YOUTUBE_MUSIC && hasMatch },
        ) { provider ->
            when (provider) {
                OnlineLyricsProvider.LRCLIB -> searchLrcLib().onFailure { failure = it }.getOrNull()
                OnlineLyricsProvider.LRC_RED -> lrcRed(title, artist, song)?.let { query to listOf(it) }
                OnlineLyricsProvider.MORNYE -> mornyeLyrics(title, artist, song)?.let { query to listOf(it) }
                OnlineLyricsProvider.SPOTIFY -> safeProviderSearch(query, title, artist, song) {
                    fetchFromSpotify(targetSong)
                }
                OnlineLyricsProvider.BETTER_LYRICS -> safeProviderSearch(query, title, artist, song) {
                    fetchFromBetterLyrics(targetSong)
                }
                OnlineLyricsProvider.NETEASE -> safeProviderSearch(query, title, artist, song) {
                    fetchFromNetease(targetSong)
                }
                OnlineLyricsProvider.KUGOU -> safeProviderSearch(query, title, artist, song) {
                    fetchFromKugou(targetSong)
                }
                OnlineLyricsProvider.YOUTUBE_MUSIC -> if (song == null) null else {
                    safeProviderSearch(query, title, artist, song) { fetchFromYouTubeMusic(song) }
                }
            }?.let { (q, results) -> q to results.sortedByDescending { lyricsQualityTier(it.lyrics) } }
        }
        return if (match != null) Result.success(match) else Result.failure(failure ?: NoLyricsFoundException())
    }

    override suspend fun searchRemote(song: Song) =
        orderedSearch(song.title.trim(), song.displayArtist.trim(), song) { searchLrcLib(song) }

    private suspend fun searchLrcLib(song: Song): Result<Pair<String, List<LyricsSearchResult>>> = withContext(Dispatchers.IO) {
        try {
            LogUtils.d(this@LyricsRepositoryImpl, "Searching remote for lyrics for: ${song.title} by ${song.displayArtist}")

            val combinedQuery = "${song.title} ${song.displayArtist}"
            val cleanTitle = song.title.trim()
            val cleanArtist = song.displayArtist.trim()

            val strategies = buildList {
                add(RemoteSearchStrategy("query+artist") {
                    lrcLibApiService.searchLyrics(query = combinedQuery, artistName = cleanArtist)
                })
                add(RemoteSearchStrategy("track+artist") {
                    lrcLibApiService.searchLyrics(trackName = cleanTitle, artistName = cleanArtist)
                })
                val primaryArtist = providerArtist(song)
                if (primaryArtist.isNotBlank() && primaryArtist != cleanArtist) {
                    add(RemoteSearchStrategy("primary_track+artist") {
                        lrcLibApiService.searchLyrics(trackName = cleanTitle, artistName = primaryArtist)
                    })
                }
                
                // Smart title cleanup strategy
                val smartTitle = cleanTitleSmart(cleanTitle)
                if (smartTitle != cleanTitle && smartTitle.isNotBlank()) {
                    LogUtils.d(this@LyricsRepositoryImpl, "Adding smart search strategy for: '$smartTitle' (orig: '$cleanTitle')")
                    add(RemoteSearchStrategy("smart_track_only") {
                        lrcLibApiService.searchLyrics(trackName = smartTitle)
                    })
                }

                add(RemoteSearchStrategy("track_only") {
                    lrcLibApiService.searchLyrics(trackName = cleanTitle)
                })
                add(RemoteSearchStrategy("query_title_only") {
                    lrcLibApiService.searchLyrics(query = cleanTitle)
                })
            }

            val uniqueResults = runStrategies(strategies)

            if (uniqueResults.isNotEmpty()) {
                val rankedMatches = rankRemoteLyricsMatches(
                    song = song,
                    responses = uniqueResults,
                    mode = RemoteLyricsMatchMode.CANDIDATE
                )
                val results = rankedMatches.mapNotNull { match ->
                    val response = match.response
                    val rawLyrics = response.syncedLyrics ?: response.plainLyrics ?: return@mapNotNull null
                    val parsedLyrics = LyricsUtils.parseLyrics(rawLyrics).copy(areFromRemote = true, provider = PROVIDER_LRCLIB)
                    if (!parsedLyrics.isValid()) {
                        LogUtils.w(this@LyricsRepositoryImpl, "Parsed lyrics are empty for: ${song.title}")
                        return@mapNotNull null
                    }
                    val hasSynced = !response.syncedLyrics.isNullOrEmpty()
                    LogUtils.d(this@LyricsRepositoryImpl, "  Found: ${response.name} by ${response.artistName} (synced: $hasSynced)")
                    LyricsSearchResult(response, parsedLyrics, rawLyrics)
                }.sortedByDescending { lyricsQualityTier(it.lyrics) }

                if (results.isNotEmpty()) {
                    val syncedCount = results.count { !it.record.syncedLyrics.isNullOrEmpty() }
                    LogUtils.d(this@LyricsRepositoryImpl, "Found ${results.size} lyrics for: ${song.title} ($syncedCount with synced)")
                    Result.success(Pair(combinedQuery, results))
                } else {
                    LogUtils.d(this@LyricsRepositoryImpl, "No matching lyrics found for: ${song.title}")
                    Result.failure(NoLyricsFoundException(combinedQuery))
                }
            } else {
                LogUtils.d(this@LyricsRepositoryImpl, "No lyrics found remotely for: ${song.title}")
                Result.failure(NoLyricsFoundException(combinedQuery))
            }
        } catch (e: Exception) {
            providerError(e)?.let { return@withContext Result.failure(it) }
            LogUtils.e(this@LyricsRepositoryImpl, e, "Error searching remote for lyrics")
            when {
                e is SocketTimeoutException -> Result.failure(LyricsException(context.getString(R.string.lyrics_fetch_timeout), e))
                e is UnknownHostException -> Result.failure(LyricsException(context.getString(R.string.lyrics_network_error), e))
                e is IOException -> Result.failure(LyricsException(context.getString(R.string.lyrics_network_error), e))
                e is HttpException -> Result.failure(LyricsException(context.getString(R.string.lyrics_server_error, e.code()), e))
                else -> Result.failure(LyricsException(context.getString(R.string.failed_to_search_for_lyrics), e))
            }
        }
    }

    override suspend fun searchRemoteByQuery(title: String, artist: String?) =
        orderedSearch(title.trim(), artist?.trim(), null) { searchLrcLibByQuery(title, artist) }

    private suspend fun searchLrcLibByQuery(title: String, artist: String?): Result<Pair<String, List<LyricsSearchResult>>> = withContext(Dispatchers.IO) {
        try {
            val cleanTitle = title.trim()
            val cleanArtist = artist?.trim()?.takeIf { it.isNotBlank() }
            val query = listOfNotNull(
                cleanTitle.takeIf { it.isNotBlank() },
                cleanArtist
            ).joinToString(" ")

            LogUtils.d(this@LyricsRepositoryImpl, "Manual lyrics search: title=$title, artist=$artist")

            val strategies = buildList {
                add(RemoteSearchStrategy("manual_query") { lrcLibApiService.searchLyrics(query = query) })
                if (!cleanArtist.isNullOrBlank()) {
                    add(
                        RemoteSearchStrategy("manual_track+artist") {
                            lrcLibApiService.searchLyrics(trackName = cleanTitle, artistName = cleanArtist)
                        }
                    )
                }
            }

            val responses = runStrategies(strategies)

            if (responses.isEmpty()) {
                return@withContext Result.failure(NoLyricsFoundException(query))
            }

            val results = responses.mapNotNull { response ->
                val rawLyrics = response.syncedLyrics ?: response.plainLyrics ?: return@mapNotNull null
                val parsed = LyricsUtils.parseLyrics(rawLyrics).copy(areFromRemote = true, provider = PROVIDER_LRCLIB)
                if (!parsed.isValid()) return@mapNotNull null

                LyricsSearchResult(response, parsed, rawLyrics)
            }.sortedByDescending { lyricsQualityTier(it.lyrics) }

            if (results.isEmpty()) {
                Result.failure(NoLyricsFoundException(query))
            } else {
                Result.success(Pair(query, results))
            }
        } catch (e: Exception) {
            providerError(e)?.let { return@withContext Result.failure(it) }
            LogUtils.e(this@LyricsRepositoryImpl, e, "Manual search failed")
            Result.failure(LyricsException(context.getString(R.string.failed_to_search_for_lyrics), e)
            )
        }
    }

    override suspend fun updateLyrics(songId: Long, lyricsContent: String, provider: String?): Unit = withContext(Dispatchers.IO) {
        LogUtils.d(this@LyricsRepositoryImpl, "Updating lyrics for songId: $songId")

        val parsedLyrics = LyricsUtils.parseLyrics(lyricsContent)
        if (!parsedLyrics.isValid()) {
            LogUtils.w(this@LyricsRepositoryImpl, "Attempted to save empty lyrics for songId: $songId")
            return@withContext
        }

        lyricsDao.insert(
             com.unshoo.pixelmusic.data.database.LyricsEntity(
                 songId = songId,
                 content = lyricsContent,
                 isSynced = parsedLyrics.synced?.isNotEmpty() == true,
                 source = provider?.let { REMOTE_SOURCE_PREFIX + it } ?: "manual"
             )
        )

        val cacheKey = generateCacheKey(songId.toString())
        lyricsCache.put(cacheKey, parsedLyrics.copy(provider = provider ?: PROVIDER_MANUAL, areFromRemote = provider != null))
        LogUtils.d(this@LyricsRepositoryImpl, "Updated and cached lyrics for songId: $songId")
    }

    override suspend fun resetLyrics(songId: Long): Unit = resetLyrics(songId.toString())

    override suspend fun resetLyrics(songId: String): Unit = withContext(Dispatchers.IO) {
        if (songId.isBlank()) return@withContext
        LogUtils.d(this, "Resetting lyrics for songId: $songId")
        val cacheKey = generateCacheKey(songId)
        lyricsCache.remove(cacheKey)
        val dbSongId = com.unshoo.pixelmusic.utils.YouTubeIdUtils.safeSongIdToLong(songId)
        try {
            lyricsDao.deleteLyrics(dbSongId)
        } catch (e: Exception) {
            Log.w(TAG, "Error removing lyrics from DB for ID: $songId (dbId=$dbSongId)", e)
        }

        // Remove both the raw song ID JSON cache (e.g. youtube_<videoId>.json) and any legacy numeric file.
        try {
            val safeFileName = songId.takeUnless { it.contains('/') || it.contains('\\') || it.contains("..") }
            if (safeFileName != null) {
                File(context.filesDir, "lyrics/$safeFileName.json").takeIf { it.exists() }?.delete()
            }
            if (dbSongId.toString() != safeFileName) {
                File(context.filesDir, "lyrics/$dbSongId.json").takeIf { it.exists() }?.delete()
            }
        } catch (e: Exception) {
            Log.w(TAG, "Error deleting JSON cache: ${e.message}")
        }
    }

    override suspend fun resetAllLyrics(): Unit = withContext(Dispatchers.IO) {
        LogUtils.d(this, "Resetting all lyrics")
        lyricsCache.evictAll()
        lyricsDao.deleteAll()
        
        // Also clear JSON cache directory
        try {
            val lyricsDir = File(context.filesDir, "lyrics")
            if (lyricsDir.exists()) {
                lyricsDir.listFiles()?.forEach { it.delete() }
            }
        } catch (e: Exception) {
            Log.w(TAG, "Error clearing JSON cache: ${e.message}")
        }
    }

    override suspend fun scanAndAssignLocalLrcFiles(
        songs: List<Song>,
        onProgress: suspend (current: Int, total: Int) -> Unit
    ): Int = withContext(Dispatchers.IO) {
        LogUtils.d(this@LyricsRepositoryImpl, "Starting bulk scan for .lrc files for ${songs.size} songs")
        val updatedCount = AtomicInteger(0)
        val processedCount = AtomicInteger(0)
        val total = songs.size

        val idsWithPersistedLyrics = songs
            .mapNotNull { it.id.toLongOrNull() }
            .chunked(900)
            .flatMap { chunk -> lyricsDao.getSongIdsWithLyrics(chunk) }
            .toHashSet()

        // Only scan songs that don't already have persisted lyrics.
        val songsToScan = songs.filter { song ->
            val songId = song.id.toLongOrNull()
            song.lyrics.isNullOrBlank() && (songId == null || songId !in idsWithPersistedLyrics)
        }
        val skippedCount = total - songsToScan.size
        processedCount.addAndGet(skippedCount)
        
        LogUtils.d(this@LyricsRepositoryImpl, "Skipping $skippedCount songs that already have lyrics. Scanning ${songsToScan.size} songs.")
        
        onProgress(processedCount.get(), total)
        
        if (songsToScan.isEmpty()) {
            return@withContext 0
        }

        val semaphore = Semaphore(8) // Limit concurrency

        coroutineScope {
            songsToScan.map { song ->
                async {
                    semaphore.withPermit {
                        try {
                            // Find lyrics file
                            val songFile = File(song.path)
                            val directory = songFile.parentFile
                            
                            if (directory != null && directory.exists()) {
                                var foundFile: File? = null
                                
                                // Strategy 1: Exact match name
                                for (extension in LyricsImportSecurity.supportedFileExtensions()) {
                                    val exactMatch = File(directory, "${songFile.nameWithoutExtension}.$extension")
                                    if (exactMatch.exists() && exactMatch.canRead()) {
                                        foundFile = exactMatch
                                        break
                                    }
                                }
                                
                                // Strategy 2: Artist - Title
                                if (foundFile == null) {
                                    val cleanArtist = song.displayArtist.replace(Regex("[^a-zA-Z0-9]"), "_")
                                    val cleanTitle = song.title.replace(Regex("[^a-zA-Z0-9]"), "_")
                                    for (extension in LyricsImportSecurity.supportedFileExtensions()) {
                                        val altMatch = File(directory, "${cleanArtist}_${cleanTitle}.$extension")
                                        if (altMatch.exists() && altMatch.canRead()) {
                                            foundFile = altMatch
                                            break
                                        }
                                    }
                                }
                                
                                if (foundFile != null) {
                                    val validated = readValidatedLocalLyrics(foundFile)
                                    if (validated != null) {
                                        try {
                                            lyricsDao.insert(
                                                 com.unshoo.pixelmusic.data.database.LyricsEntity(
                                                     songId = com.unshoo.pixelmusic.utils.YouTubeIdUtils.safeSongIdToLong(song.id),
                                                     content = validated.sanitizedContent,
                                                     isSynced = validated.parsedLyrics.synced?.isNotEmpty() == true,
                                                     source = "local_file"
                                                 )
                                            )
                                            updatedCount.incrementAndGet()
                                            LogUtils.d(this@LyricsRepositoryImpl, "Auto-assigned lyrics from ${foundFile.name}")
                                        } catch (e: Exception) {
                                            Log.w(TAG, "Skipping DB update for ID in scanner: ${song.id}", e)
                                        }
                                    }
                                }
                            }
                        } catch (e: Exception) {
                            Log.w(TAG, "Error scanning lyrics for ${song.title}: ${e.message}")
                        }
                        
                        val current = processedCount.incrementAndGet()
                        if (current % 20 == 0 || current == total) {
                            onProgress(current, total)
                        }
                    }
                }
            }.awaitAll()
        }
        
        LogUtils.d(this@LyricsRepositoryImpl, "Bulk scan complete. Updated ${updatedCount.get()} songs.")
        return@withContext updatedCount.get()
    }

    @Volatile
    private var providerPurgeChecked = false

    /**
     * NetEase and KuGou lyrics used to be accepted on title and length alone, so a song could
     * get another artist's lyrics with the same title. Once, drop those saved results (database
     * rows and JSON files); they are fetched again with the artist check.
     */
    private suspend fun purgeUnverifiedProviderMatchesOnce() {
        if (providerPurgeChecked) return
        providerPurgeChecked = true
        val prefs = context.getSharedPreferences("lyrics_maintenance", Context.MODE_PRIVATE)
        if (!prefs.getBoolean(KEY_PROVIDER_ARTIST_PURGE, false)) {
            runCatching {
                val sources = listOf("${REMOTE_SOURCE_PREFIX}NetEase", "${REMOTE_SOURCE_PREFIX}KuGou")
                lyricsDao.deleteBySource(sources)
                File(context.filesDir, "lyrics").listFiles()?.forEach { file ->
                    val provider = runCatching { org.json.JSONObject(file.readText()).optString("provider") }.getOrNull()
                    if (provider == "NetEase" || provider == "KuGou") file.delete()
                }
                lyricsCache.evictAll()
                prefs.edit().putBoolean(KEY_PROVIDER_ARTIST_PURGE, true).apply()
                Log.d(TAG, "Dropped saved NetEase/KuGou lyrics matched without an artist check")
            }.onFailure { Log.w(TAG, "Lyrics provider purge failed: ${it.message}") }
        }
        if (!prefs.getBoolean(KEY_LASTWAVE_REMOVAL_PURGE, false)) {
            runCatching {
                lyricsDao.deleteBySource(listOf("${REMOTE_SOURCE_PREFIX}$LEGACY_LASTWAVE_PROVIDER"))
                File(context.filesDir, "lyrics").listFiles()?.forEach { file ->
                    val provider = runCatching { org.json.JSONObject(file.readText()).optString("provider") }.getOrNull()
                    if (provider == LEGACY_LASTWAVE_PROVIDER) file.delete()
                }
                lyricsCache.evictAll()
                prefs.edit().putBoolean(KEY_LASTWAVE_REMOVAL_PURGE, true).apply()
                Log.d(TAG, "Dropped saved Lastwave Lyrics cache entries after switching to lrc.red")
            }.onFailure { Log.w(TAG, "Lastwave lyrics purge failed: ${it.message}") }
        }
    }

    override fun clearCache() {
        LogUtils.d(this, "Clearing lyrics in-memory cache")
        lyricsCache.evictAll()
    }

    private fun generateCacheKey(songId: String): String = songId

    private fun createTempFileFromUri(uri: Uri): File? {
        return try {
            context.contentResolver.openInputStream(uri)?.use { inputStream ->
                val fileName = context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        val nameIndex = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                        if (nameIndex >= 0) cursor.getString(nameIndex) else "temp_audio"
                    } else "temp_audio"
                } ?: "temp_audio"

                val tempFile = File.createTempFile("lyrics_", "_$fileName", context.cacheDir)
                FileOutputStream(tempFile).use { output ->
                    inputStream.copyTo(output)
                }
                tempFile
            }
        } catch (e: Exception) {
            LogUtils.e(this, e, "Error creating temp file from URI")
            null
        }
    }

    private fun cleanTitleSmart(title: String): String {
        // 1. Remove leading digits/spaces/dots/hyphens (e.g., "01 ", "01. ", "01 - ")
        var cleaned = title.replace(Regex("^[\\d\\s.\\-]+"), "")
        
        // 2. Truncate at first special char (-, (, ))
        // "Taare Ginn - Envy" -> "Taare Ginn "
        // "Song (Feat. X)" -> "Song "
        val splitRegex = Regex("[-()]")
        cleaned = cleaned.split(splitRegex).firstOrNull() ?: cleaned
        
        // 3. Trim whitespace
        return cleaned.trim()
    }
}

data class LyricsSearchResult(val record: LrcLibResponse, val lyrics: Lyrics, val rawLyrics: String)

data class NoLyricsFoundException(val query: String? = null) : Exception()

class LyricsException(message: String, cause: Throwable? = null) : Exception(message, cause)
