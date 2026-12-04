package com.unshoo.pixelmusic.data.supporters

import android.content.Context
import com.unshoo.pixelmusic.data.repository.AppUpdateRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request
import timber.log.Timber

@Serializable
data class Supporter(
    val name: String = "",
    val amount: Double = 0.0,
    val currency: String = "INR",
    val message: String? = null,
) {
    /** Rough USD value so mixed currencies sort sensibly; unknown codes count 1:1. */
    val sortValue: Double get() = amount * (ApproxUsdRate[currency.trim().uppercase()] ?: 1.0)
}

/** Approximate rates, only used for ordering the list (never shown). */
private val ApproxUsdRate = mapOf(
    "USD" to 1.0,
    "INR" to 0.012,
    "EUR" to 1.08,
    "GBP" to 1.27,
    "CAD" to 0.73,
    "AUD" to 0.66,
    "JPY" to 0.0067,
)

@Serializable
private data class SupportersFile(
    val supporters: List<Supporter> = emptyList(),
)

data class SupportersState(
    /** Sorted highest first; empty when nobody is listed (yet). */
    val supporters: List<Supporter> = emptyList(),
    /** True until the cache or bundled copy has been read once. */
    val isLoading: Boolean = true,
    val isRefreshing: Boolean = false,
    /** Set when the last network refresh failed; [supporters] then holds the cached copy. */
    val refreshFailed: Boolean = false,
)

/**
 * Maintained supporters list, published as `metadata/supporters/supporters.json` on the main branch.
 * Read order: local cache (last good download) -> bundled asset; a network refresh then replaces it.
 */
@Singleton
class SupportersRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    private val okHttpClient: OkHttpClient,
) {
    /** The file on GitHub carries // help comments, so parse leniently. */
    @OptIn(ExperimentalSerializationApi::class)
    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        coerceInputValues = true
        allowComments = true
        allowTrailingComma = true
    }

    companion object {
        /** Repository that holds metadata/supporters/supporters.json (this source tree's origin). */
        const val SUPPORTERS_REPO_NAME = "ThePixelMusic"
        const val SUPPORTERS_RAW_URL =
            "https://raw.githubusercontent.com/${AppUpdateRepository.GITHUB_REPO_OWNER}/" +
                "$SUPPORTERS_REPO_NAME/main/metadata/supporters/supporters.json"
        private const val CACHE_FILE_NAME = "supporters_cache.json"
        private const val BUNDLED_ASSET = "supporters.json"
        private val REFRESH_INTERVAL_MS = TimeUnit.HOURS.toMillis(3)
    }

    private val httpClient: OkHttpClient by lazy {
        okHttpClient.newBuilder()
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(10, TimeUnit.SECONDS)
            .build()
    }

    private val cacheFile: File get() = File(context.filesDir, CACHE_FILE_NAME)
    private val mutex = Mutex()
    private var localLoaded = false

    private val _state = MutableStateFlow(SupportersState())
    val state: StateFlow<SupportersState> = _state.asStateFlow()

    /** Loads the cached copy, then refreshes from GitHub if the cache is older than a few hours. */
    suspend fun refreshIfStale(force: Boolean = false) {
        mutex.withLock {
            if (!localLoaded) {
                val local = withContext(Dispatchers.IO) { readLocal() }
                _state.update { it.copy(supporters = local, isLoading = false) }
                localLoaded = true
            }
            val age = System.currentTimeMillis() - cacheFile.lastModified()
            if (!force && cacheFile.exists() && age in 0 until REFRESH_INTERVAL_MS) return

            _state.update { it.copy(isRefreshing = true) }
            val fetched = withContext(Dispatchers.IO) { fetchRemote() }
            _state.update { current ->
                if (fetched != null) {
                    current.copy(supporters = fetched, isRefreshing = false, refreshFailed = false)
                } else {
                    current.copy(isRefreshing = false, refreshFailed = true)
                }
            }
        }
    }

    private fun readLocal(): List<Supporter> {
        val cached = runCatching { cacheFile.takeIf { it.exists() }?.readText() }.getOrNull()
        cached?.let { text -> parse(text)?.let { return it } }
        val bundled = runCatching {
            context.assets.open(BUNDLED_ASSET).bufferedReader().use { it.readText() }
        }.getOrNull()
        return bundled?.let { parse(it) }.orEmpty()
    }

    /** Returns the new list, or null when the download failed (cache is kept as is). */
    private fun fetchRemote(): List<Supporter>? {
        return try {
            val request = Request.Builder()
                .url(SUPPORTERS_RAW_URL)
                .header("Accept", "application/json, text/plain")
                .header("Cache-Control", "no-cache")
                .build()
            httpClient.newCall(request).execute().use { response ->
                when {
                    response.isSuccessful -> {
                        val body = response.body?.string() ?: return null
                        val parsed = parse(body) ?: return null
                        cacheFile.writeText(body)
                        parsed
                    }
                    else -> {
                        Timber.w("Supporters refresh failed: HTTP %d", response.code)
                        null
                    }
                }
            }
        } catch (e: Exception) {
            Timber.w(e, "Supporters refresh failed")
            null
        }
    }

    private fun parse(text: String): List<Supporter>? = runCatching {
        json.decodeFromString(SupportersFile.serializer(), text).supporters
            .filter { it.name.isNotBlank() }
            .sortedWith(compareByDescending<Supporter> { it.sortValue }.thenBy { it.name.lowercase() })
    }.onFailure { Timber.w(it, "Could not parse supporters file") }.getOrNull()
}
