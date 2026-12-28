package com.unshoo.pixelmusic.presentation.viewmodel

import android.content.Context
import com.unshoo.pixelmusic.data.feed.FeedInnerTubeApi
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.unshoo.pixelmusic.data.lossless.LosslessStreamResolver
import com.unshoo.pixelmusic.data.lossless.SourceCheckResult
import com.unshoo.pixelmusic.data.lossless.SourceCheckService
import com.unshoo.pixelmusic.data.lossless.applemusic.AppleMusicAudioProvider
import com.unshoo.pixelmusic.data.lossless.applemusic.AppleSignIn
import com.unshoo.pixelmusic.data.lossless.audiosource.AudioSourceConfig
import com.unshoo.pixelmusic.data.lossless.constants.AddonsEnabledKey
import com.unshoo.pixelmusic.data.lossless.constants.AppleMusicDevTokenKey
import com.unshoo.pixelmusic.data.lossless.constants.AppleMusicMediaUserTokenKey
import com.unshoo.pixelmusic.data.lossless.constants.AppleMusicQuality
import com.unshoo.pixelmusic.data.lossless.constants.AppleMusicQualityKey
import com.unshoo.pixelmusic.data.lossless.constants.AppleMusicSourceEnabledKey
import com.unshoo.pixelmusic.data.lossless.constants.AudioSourceOrderKey
import com.unshoo.pixelmusic.data.lossless.constants.AudioSourceType
import com.unshoo.pixelmusic.data.lossless.constants.MonochromeEnabledKey
import com.unshoo.pixelmusic.data.lossless.constants.MonochromeInstancesKey
import com.unshoo.pixelmusic.data.lossless.constants.DeezerAccountNameKey
import com.unshoo.pixelmusic.data.lossless.constants.DeezerAccountPremiumKey
import com.unshoo.pixelmusic.data.lossless.constants.DeezerArlKey
import com.unshoo.pixelmusic.data.lossless.constants.DeezerAudioQuality
import com.unshoo.pixelmusic.data.lossless.constants.DeezerAudioQualityKey
import com.unshoo.pixelmusic.data.lossless.constants.DeezerEnabledKey
import com.unshoo.pixelmusic.data.lossless.constants.LocalPlaybackEnabledKey
import com.unshoo.pixelmusic.data.lossless.constants.LosslessStreamingEnabledKey
import com.unshoo.pixelmusic.data.lossless.constants.TelegramPlaybackEnabledKey
import com.unshoo.pixelmusic.data.lossless.constants.UnifiedSourceOrderKey
import com.unshoo.pixelmusic.data.lossless.constants.PoolApiKeyKey
import com.unshoo.pixelmusic.data.lossless.constants.PoolBaseUrlKey
import com.unshoo.pixelmusic.data.lossless.constants.QobuzAudioQuality
import com.unshoo.pixelmusic.data.lossless.constants.QobuzAudioQualityKey
import com.unshoo.pixelmusic.data.lossless.constants.QobuzEnabledKey
import com.unshoo.pixelmusic.data.lossless.constants.QobuzInstancesKey
import com.unshoo.pixelmusic.data.lossless.constants.QobuzTokensKey
import com.unshoo.pixelmusic.data.lossless.constants.QobuzVerifiedInstancesKey
import com.unshoo.pixelmusic.data.lossless.constants.QobuzVerifiedTokensKey
import com.unshoo.pixelmusic.data.lossless.constants.TidalAccessTokenKey
import com.unshoo.pixelmusic.data.lossless.constants.TidalAccountFirstKey
import com.unshoo.pixelmusic.data.lossless.constants.TidalAccountNameKey
import com.unshoo.pixelmusic.data.lossless.constants.TidalAudioQuality
import com.unshoo.pixelmusic.data.lossless.constants.TidalAudioQualityKey
import com.unshoo.pixelmusic.data.lossless.constants.TidalAuthFlowKey
import com.unshoo.pixelmusic.data.lossless.constants.TidalCountryCodeKey
import com.unshoo.pixelmusic.data.lossless.constants.TidalEnabledKey
import com.unshoo.pixelmusic.data.lossless.constants.TidalInstancesKey
import com.unshoo.pixelmusic.data.lossless.constants.TidalNeedsReloginKey
import com.unshoo.pixelmusic.data.lossless.constants.TidalRefreshTokenKey
import com.unshoo.pixelmusic.data.lossless.constants.TidalSubscriptionKey
import com.unshoo.pixelmusic.data.lossless.constants.TidalSubscriptionStatus
import com.unshoo.pixelmusic.data.lossless.constants.TidalTokenExpiryKey
import com.unshoo.pixelmusic.data.lossless.constants.TidalUserIdKey
import com.unshoo.pixelmusic.data.lossless.deezer.DeezerAudioProvider
import com.unshoo.pixelmusic.data.lossless.pool.PoolAccountManager
import com.unshoo.pixelmusic.data.lossless.qobuz.QobuzAudioProvider
import com.unshoo.pixelmusic.data.lossless.qobuz.QobuzToken
import com.unshoo.pixelmusic.data.lossless.qobuz.SourceInputParsing
import com.unshoo.pixelmusic.data.lossless.tidal.TidalInstanceHealthManager
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import timber.log.Timber
import javax.inject.Inject

/** Snapshot of every lossless-source preference, read straight from the shared DataStore. */
data class LosslessSourcesUiState(
    val losslessEnabled: Boolean = LosslessStreamResolver.defaultEnabled(),
    val poolApiKey: String = "",
    val poolBaseUrl: String = "",
    val poolBuildTimeKeyPresent: Boolean = com.unshoo.pixelmusic.BuildConfig.SOURCE_PROVIDER_KEY.isNotBlank(),
    val poolEffectiveBaseUrl: String = com.unshoo.pixelmusic.BuildConfig.SOURCE_PROVIDER_URL,
    val sourceOrder: List<AudioSourceType> =
        listOf(AudioSourceType.MONOCHROME, AudioSourceType.TIDAL, AudioSourceType.QOBUZ, AudioSourceType.DEEZER, AudioSourceType.APPLE),
    // Monochrome
    val monochromeEnabled: Boolean = false,
    // Tidal
    val tidalEnabled: Boolean = true,
    val tidalQuality: TidalAudioQuality = TidalAudioQuality.FLAC,
    val tidalAccountFirst: Boolean = true,
    val tidalAccountName: String = "",
    val tidalSignedIn: Boolean = false,
    val tidalNeedsRelogin: Boolean = false,
    val tidalSubscription: TidalSubscriptionStatus = TidalSubscriptionStatus.UNKNOWN,
    val tidalInstances: String = "",
    val tidalHealthyInstances: Int = 0,
    // Qobuz
    val qobuzEnabled: Boolean = false,
    val qobuzQuality: QobuzAudioQuality = QobuzAudioQuality.FLAC,
    val qobuzTokens: List<QobuzToken> = emptyList(),
    val qobuzInstances: String = "",
    // Deezer
    val deezerEnabled: Boolean = false,
    val deezerQuality: DeezerAudioQuality = DeezerAudioQuality.FLAC,
    val deezerAccountName: String = "",
    val deezerSignedIn: Boolean = false,
    val deezerAccountPremium: Boolean = false,
    // Apple Music
    val appleEnabled: Boolean = true,
    val appleQuality: AppleMusicQuality = AppleMusicQuality.LOSSLESS,
    val appleMediaUserToken: String = "",
    val appleDevToken: String = "",
    val saavnEnabled: Boolean = false,
    val localEnabled: Boolean = true,
    val telegramEnabled: Boolean = true,
    val telegramConnected: Boolean = false,
    val telegramChannelCount: Int = 0,
    val poolEnabled: Boolean = true,
    val unifiedOrder: List<String> = emptyList(),
    val monochromeCustomInstances: String = "",
)

data class PoolCounts(
    val tidal: Int = 0,
    val qobuz: Int = 0,
    val deezer: Int = 0,
    val apple: Int = 0,
    val amazon: Int = 0,
) {
    val total: Int get() = tidal + qobuz + deezer + apple + amazon
}

@HiltViewModel
class LosslessSourcesViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val dataStore: DataStore<Preferences>,
    private val catalog: FeedInnerTubeApi,
    private val telegramRepository: com.unshoo.pixelmusic.data.telegram.TelegramRepository,
    private val musicRepository: com.unshoo.pixelmusic.data.repository.MusicRepository,
) : ViewModel() {

    private companion object {
        val LOSSLESS_TYPES = setOf(
            AudioSourceType.MONOCHROME,
            AudioSourceType.TIDAL,
            AudioSourceType.QOBUZ,
            AudioSourceType.DEEZER,
            AudioSourceType.APPLE
        )
    }

    val uiState: StateFlow<LosslessSourcesUiState> =
        combine(
            dataStore.data,
            telegramRepository.authorizationState
                .map { it is org.drinkless.tdlib.TdApi.AuthorizationStateReady }
                .distinctUntilChanged(),
            musicRepository.getAllTelegramChannels().map { it.size }.distinctUntilChanged(),
        ) { p, tgConnected, tgChannelCount ->
            val losslessEnabled = p[LosslessStreamingEnabledKey] ?: LosslessStreamResolver.defaultEnabled()
            LosslessSourcesUiState(
                losslessEnabled = losslessEnabled,
                poolApiKey = p[PoolApiKeyKey].orEmpty(),
                poolBaseUrl = p[PoolBaseUrlKey].orEmpty(),
                poolEffectiveBaseUrl = PoolAccountManager.baseUrlOrNull.orEmpty(),
                sourceOrder = AudioSourceConfig.parseOrder(p[AudioSourceOrderKey]?.ifBlank { null }).filter { it in LOSSLESS_TYPES },
                monochromeEnabled = p[MonochromeEnabledKey] ?: losslessEnabled,
                tidalEnabled = p[TidalEnabledKey] ?: true,
                tidalQuality = enumOrDefault(p[TidalAudioQualityKey], TidalAudioQuality.FLAC),
                tidalAccountFirst = p[TidalAccountFirstKey] ?: true,
                tidalAccountName = p[TidalAccountNameKey].orEmpty(),
                tidalSignedIn = !p[TidalAccessTokenKey].isNullOrBlank(),
                tidalNeedsRelogin = p[TidalNeedsReloginKey] ?: false,
                tidalSubscription = enumOrDefault(p[TidalSubscriptionKey], TidalSubscriptionStatus.UNKNOWN),
                tidalInstances = p[TidalInstancesKey].orEmpty(),
                tidalHealthyInstances = runCatching { TidalInstanceHealthManager.healthyUrls(context).size }.getOrDefault(0),
                qobuzEnabled = p[QobuzEnabledKey] ?: false,
                qobuzQuality = enumOrDefault(p[QobuzAudioQualityKey], QobuzAudioQuality.FLAC),
                qobuzTokens = QobuzToken.listFromJson(p[QobuzTokensKey]),
                qobuzInstances = p[QobuzInstancesKey].orEmpty(),
                deezerEnabled = p[DeezerEnabledKey] ?: false,
                deezerQuality = enumOrDefault(p[DeezerAudioQualityKey], DeezerAudioQuality.FLAC),
                deezerAccountName = p[DeezerAccountNameKey].orEmpty(),
                deezerSignedIn = !p[DeezerArlKey].isNullOrBlank(),
                deezerAccountPremium = p[DeezerAccountPremiumKey] ?: false,
                appleEnabled = p[AppleMusicSourceEnabledKey] ?: true,
                appleQuality = enumOrDefault(p[AppleMusicQualityKey], AppleMusicQuality.LOSSLESS),
                appleMediaUserToken = p[AppleMusicMediaUserTokenKey].orEmpty(),
                appleDevToken = p[AppleMusicDevTokenKey].orEmpty(),
                saavnEnabled = p[androidx.datastore.preferences.core.booleanPreferencesKey("enable_saavn_streaming")] ?: false,
                localEnabled = p[LocalPlaybackEnabledKey] ?: true,
                telegramEnabled = p[TelegramPlaybackEnabledKey] ?: true,
                telegramConnected = tgConnected,
                telegramChannelCount = tgChannelCount,
                poolEnabled = p[androidx.datastore.preferences.core.booleanPreferencesKey("sourcePoolEnabled")] ?: true,
                unifiedOrder = com.unshoo.pixelmusic.data.addons.AddonManager.readUnifiedOrder(p),
                monochromeCustomInstances = p[MonochromeInstancesKey].orEmpty(),
            )
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), LosslessSourcesUiState())

    private val _poolCounts = MutableStateFlow(currentPoolCounts())
    val poolCounts: StateFlow<PoolCounts> = _poolCounts.asStateFlow()

    private val _busy = MutableStateFlow<Set<String>>(emptySet())

    /** Keys of long-running actions currently in flight ("pool", "TIDAL", "QOBUZ", ...). */
    val busy: StateFlow<Set<String>> = _busy.asStateFlow()

    val checkResults: StateFlow<Map<AudioSourceType, SourceCheckResult>> = SourceCheckService.results
    val poolCheckResult: StateFlow<SourceCheckResult?> = SourceCheckService.poolResult
    val monochromeSessionState: StateFlow<com.unshoo.pixelmusic.data.addons.MonochromeSessionUiState> =
        com.unshoo.pixelmusic.data.addons.MonochromeSessions.shared.state

    private val _lastMessage = MutableStateFlow<String?>(null)
    val lastMessage: StateFlow<String?> = _lastMessage.asStateFlow()

    private val _poolStatusReport = MutableStateFlow<PoolAccountManager.PoolStatusReport?>(null)
    val poolStatusReport: StateFlow<PoolAccountManager.PoolStatusReport?> = _poolStatusReport.asStateFlow()

    fun consumeMessage() {
        _lastMessage.value = null
    }

    init {
        viewModelScope.launch(Dispatchers.IO) {
            runCatching { com.unshoo.pixelmusic.data.addons.MonochromeSessions.shared.refreshState() }
            runCatching { PoolAccountManager.loadCached(context) }
            _poolCounts.value = currentPoolCounts()
            fetchPoolStatus()
        }
    }

    fun verifyMonochromeSession() {
        viewModelScope.launch(Dispatchers.IO) {
            dataStore.edit { prefs ->
                prefs[MonochromeEnabledKey] = true
                prefs[LosslessStreamingEnabledKey] = true
            }
            com.unshoo.pixelmusic.data.addons.MonochromeSessions.shared.verifyInteractive()
        }
    }

    private inline fun <reified T : Enum<T>> enumOrDefault(raw: String?, default: T): T =
        raw?.let { value -> enumValues<T>().firstOrNull { it.name == value } } ?: default

    private fun currentPoolCounts() =
        PoolCounts(
            tidal = PoolAccountManager.tidalAccounts().size,
            qobuz = PoolAccountManager.qobuzAccounts().size,
            deezer = PoolAccountManager.deezerAccounts().size,
            apple = PoolAccountManager.appleMusicAccounts().size,
            amazon = PoolAccountManager.amazonAccounts().size,
        )

    private fun <T> set(key: Preferences.Key<T>, value: T?) {
        viewModelScope.launch {
            dataStore.edit { prefs -> if (value == null) prefs.remove(key) else prefs[key] = value }
        }
    }

    private fun withBusy(tag: String, block: suspend () -> Unit) {
        viewModelScope.launch(Dispatchers.IO) {
            _busy.update { it + tag }
            try {
                block()
            } catch (t: Throwable) {
                Timber.tag("LosslessSettings").w(t, "Action %s failed", tag)
                _lastMessage.value = t.message ?: "Action failed"
            } finally {
                _busy.update { it - tag }
            }
        }
    }

    // ── Global / pool ─────────────────────────────────────────────────────────────────────────

    fun setLosslessEnabled(enabled: Boolean) {
        // Download quality follows the master switch: turning lossless OFF falls back from
        // Max (Lossless) to High and remembers it; turning it back ON restores Max.
        // Turning master ON auto-enables Monochrome; turning it OFF disables all sources and addons.
        viewModelScope.launch {
            dataStore.edit { prefs ->
                prefs[LosslessStreamingEnabledKey] = enabled
                if (enabled) {
                    prefs[MonochromeEnabledKey] = true
                    val wifiQualityKey = androidx.datastore.preferences.core.stringPreferencesKey("streaming_audio_quality_wifi")
                    val currentWifi = prefs[wifiQualityKey]
                    if (currentWifi.isNullOrBlank() || currentWifi == com.unshoo.pixelmusic.data.preferences.StreamingAudioQuality.AUTO.name) {
                        prefs[wifiQualityKey] = com.unshoo.pixelmusic.data.preferences.StreamingAudioQuality.LOSSLESS.name
                    }
                } else {
                    prefs[MonochromeEnabledKey] = false
                    prefs[TidalEnabledKey] = false
                    prefs[QobuzEnabledKey] = false
                    prefs[DeezerEnabledKey] = false
                    prefs[AppleMusicSourceEnabledKey] = false
                    prefs[AddonsEnabledKey] = false
                }
                val downloadKey = androidx.datastore.preferences.core.stringPreferencesKey("download_audio_quality")
                val restoreKey = androidx.datastore.preferences.core.booleanPreferencesKey("download_quality_was_lossless")
                if (!enabled) {
                    if (prefs[downloadKey] == com.unshoo.pixelmusic.data.preferences.DownloadAudioQuality.MAX.name) {
                        prefs[downloadKey] = com.unshoo.pixelmusic.data.preferences.DownloadAudioQuality.HIGH.name
                        prefs[restoreKey] = true
                    }
                } else if (prefs[restoreKey] == true) {
                    prefs[downloadKey] = com.unshoo.pixelmusic.data.preferences.DownloadAudioQuality.MAX.name
                    prefs.remove(restoreKey)
                }
            }
            if (!enabled) {
                withContext(Dispatchers.IO) {
                    com.unshoo.pixelmusic.data.addons.AddonManager.setAllAddonsEnabled(context, false)
                }
                LosslessStreamResolver.clearAll()
            }
        }
        if (enabled && (uiState.value.poolApiKey.isNotBlank() || com.unshoo.pixelmusic.BuildConfig.SOURCE_PROVIDER_KEY.isNotBlank() || PoolAccountManager.hasReadKey)) {
            refreshPool(force = true)
        }
    }

    fun savePoolApiKey(key: String) {
        val trimmed = key.trim()
        viewModelScope.launch {
            dataStore.edit { prefs ->
                if (trimmed.isBlank()) {
                    prefs.remove(PoolApiKeyKey)
                } else {
                    prefs[PoolApiKeyKey] = trimmed
                    // Entering a key is an explicit opt-in; turn the feature on unless the user
                    // already decided otherwise.
                    if (prefs[LosslessStreamingEnabledKey] == null) prefs[LosslessStreamingEnabledKey] = true
                }
            }
            PoolAccountManager.applyRuntimeConfig(uiState.value.poolBaseUrl, trimmed)
            checkPool()
        }
    }

    fun savePoolBaseUrl(url: String) {
        val trimmed = url.trim()
        viewModelScope.launch {
            dataStore.edit { prefs -> if (trimmed.isBlank()) prefs.remove(PoolBaseUrlKey) else prefs[PoolBaseUrlKey] = trimmed }
            PoolAccountManager.applyRuntimeConfig(trimmed, uiState.value.poolApiKey)
            checkPool()
        }
    }

    fun refreshPool(force: Boolean = true) =
        withBusy("pool") {
            PoolAccountManager.refresh(context, force = force)
            _poolCounts.value = currentPoolCounts()
            PoolAccountManager.lastFeedError?.let { _lastMessage.value = it }
        }

    fun checkPool() =
        withBusy("pool") {
            SourceCheckService.checkPool(context)
            _poolCounts.value = currentPoolCounts()
            fetchPoolStatus()
        }

    fun fetchPoolStatus() =
        withBusy("pool_status") {
            val report = PoolAccountManager.fetchPoolStatus(uiState.value.poolBaseUrl)
            _poolStatusReport.value = report
        }

    suspend fun searchTestSongs(query: String) = catalog.searchSongs(query, limit = 5)

    fun checkSource(source: AudioSourceType) =
        withBusy(source.name) {
            SourceCheckService.check(source, context)
            _poolCounts.value = currentPoolCounts()
        }

    /**
     * Persists the user's lossless order. Non-lossless entries of ArchiveTune's full order
     * (Qobuz backup, JioSaavn, YouTube) are kept after the lossless block so the stored string
     * stays a valid AudioSourceConfig order.
     */
    fun setSourceOrder(order: List<AudioSourceType>) {
        val lossless = order.filter { it in LOSSLESS_TYPES }.distinct()
        val rest = AudioSourceConfig.DEFAULT_ORDER.filterNot { it in LOSSLESS_TYPES }
        set(AudioSourceOrderKey, (lossless + rest).joinToString(",") { it.name })
        LosslessStreamResolver.clearAll()
    }

    fun clearResolvedCache() {
        LosslessStreamResolver.clearAll()
        _lastMessage.value = "Cleared resolved lossless streams"
    }

    // ── Monochrome ────────────────────────────────────────────────────────────────────────────

    private fun setBuiltInSource(key: Preferences.Key<Boolean>, enabled: Boolean) {
        viewModelScope.launch {
            dataStore.edit { prefs ->
                prefs[key] = enabled
                if (enabled) prefs[LosslessStreamingEnabledKey] = true
            }
            LosslessStreamResolver.clearAll()
        }
    }

    fun setMonochromeEnabled(enabled: Boolean) {
        setBuiltInSource(MonochromeEnabledKey, enabled)
    }

    // ── Tidal ─────────────────────────────────────────────────────────────────────────────────

    fun setTidalEnabled(enabled: Boolean) {
        setBuiltInSource(TidalEnabledKey, enabled)
        if (enabled && PoolAccountManager.isEnabled) refreshPool(force = true)
    }

    fun setTidalQuality(quality: TidalAudioQuality) {
        set(TidalAudioQualityKey, quality.name)
        LosslessStreamResolver.clearAll()
    }

    fun setTidalAccountFirst(enabled: Boolean) = set(TidalAccountFirstKey, enabled)

    fun setTidalInstances(raw: String) {
        val normalized = SourceInputParsing.parseUrls(raw).joinToString("\n")
        set(TidalInstancesKey, normalized)
        refreshTidalInstances()
    }

    fun refreshTidalInstances() =
        withBusy("tidal_instances") {
            val records = TidalInstanceHealthManager.refresh(context, includeDiscovery = true, staggered = false)
            _lastMessage.value = "Tidal instances: ${records.count { it.isHealthy }} healthy of ${records.size}"
        }

    fun signOutTidal() {
        viewModelScope.launch {
            dataStore.edit { prefs ->
                prefs.remove(TidalAccessTokenKey)
                prefs.remove(TidalRefreshTokenKey)
                prefs.remove(TidalTokenExpiryKey)
                prefs.remove(TidalAccountNameKey)
                prefs.remove(TidalUserIdKey)
                prefs.remove(TidalCountryCodeKey)
                prefs.remove(TidalAuthFlowKey)
                prefs.remove(TidalSubscriptionKey)
                prefs[TidalNeedsReloginKey] = false
            }
            LosslessStreamResolver.clearAll()
        }
    }

    // ── Qobuz ─────────────────────────────────────────────────────────────────────────────────

    fun setQobuzEnabled(enabled: Boolean) {
        setBuiltInSource(QobuzEnabledKey, enabled)
        if (enabled && PoolAccountManager.isEnabled) refreshPool(force = true)
    }

    fun setQobuzQuality(quality: QobuzAudioQuality) {
        set(QobuzAudioQualityKey, quality.name)
        LosslessStreamResolver.clearAll()
    }

    fun setQobuzInstances(raw: String) {
        val normalized = SourceInputParsing.parseUrls(raw).joinToString("\n")
        set(QobuzInstancesKey, normalized)
        set(QobuzVerifiedInstancesKey, null)
    }

    /**
     * Accepts the same inputs ArchiveTune's Qobuz settings sheet does: raw tokens, `token:appId:secret`
     * triples, or JSON lists — see SourceInputParsing.parseQobuzTokens.
     */
    fun addQobuzTokens(raw: String) {
        viewModelScope.launch {
            val parsed = SourceInputParsing.parseQobuzTokens(raw)
            if (parsed.isEmpty()) {
                _lastMessage.value = "No Qobuz token found in the pasted text"
                return@launch
            }
            dataStore.edit { prefs ->
                val existing = QobuzToken.listFromJson(prefs[QobuzTokensKey])
                val merged = (existing.filterNot { e -> parsed.any { it.token == e.token } } + parsed)
                prefs[QobuzTokensKey] = QobuzToken.listToJson(merged)
                prefs.remove(QobuzVerifiedTokensKey)
                prefs[QobuzEnabledKey] = true
                prefs[LosslessStreamingEnabledKey] = true
            }
            _lastMessage.value = "Added ${parsed.size} Qobuz token(s)"
        }
    }

    fun removeQobuzToken(token: QobuzToken) {
        viewModelScope.launch {
            dataStore.edit { prefs ->
                val existing = QobuzToken.listFromJson(prefs[QobuzTokensKey])
                prefs[QobuzTokensKey] = QobuzToken.listToJson(existing.filterNot { it.token == token.token })
                prefs.remove(QobuzVerifiedTokensKey)
            }
            QobuzAudioProvider.setTokens(emptyList())
        }
    }

    // ── Deezer ────────────────────────────────────────────────────────────────────────────────

    fun setDeezerEnabled(enabled: Boolean) {
        setBuiltInSource(DeezerEnabledKey, enabled)
        if (enabled && PoolAccountManager.isEnabled) refreshPool(force = true)
    }

    fun setDeezerQuality(quality: DeezerAudioQuality) {
        set(DeezerAudioQualityKey, quality.name)
        LosslessStreamResolver.clearAll()
    }

    fun signOutDeezer() {
        viewModelScope.launch {
            dataStore.edit { prefs ->
                prefs.remove(DeezerArlKey)
                prefs.remove(DeezerAccountNameKey)
                prefs.remove(DeezerAccountPremiumKey)
            }
            DeezerAudioProvider.setManualArl(null)
            LosslessStreamResolver.clearAll()
        }
    }

    // ── Apple Music ───────────────────────────────────────────────────────────────────────────

    fun setAppleEnabled(enabled: Boolean) {
        setBuiltInSource(AppleMusicSourceEnabledKey, enabled)
        if (enabled && PoolAccountManager.isEnabled) refreshPool(force = true)
    }

    fun setAppleQuality(quality: AppleMusicQuality) {
        set(AppleMusicQualityKey, quality.name)
        LosslessStreamResolver.clearAll()
    }

    /** Manual token entry; verifies the pair against `/v1/me/storefront` before persisting (ArchiveTune behaviour). */
    fun saveAppleTokens(mediaUserToken: String, devToken: String) =
        withBusy("APPLE") {
            val media = mediaUserToken.trim()
            if (media.isBlank()) return@withBusy
            val dev = if (devToken.isBlank()) {
                AppleSignIn.verify(media, null)
            } else {
                devToken.trim().takeIf { AppleMusicAudioProvider.verifyTokens(media, it) }
            }
            if (dev == null) {
                _lastMessage.value = "Apple Music rejected that token pair"
                return@withBusy
            }
            dataStore.edit { prefs ->
                prefs[AppleMusicMediaUserTokenKey] = media
                prefs[AppleMusicDevTokenKey] = dev
                prefs[AppleMusicSourceEnabledKey] = true
                prefs[LosslessStreamingEnabledKey] = true
            }
            SourceCheckService.invalidate(AudioSourceType.APPLE)
            LosslessStreamResolver.clearAll()
            _lastMessage.value = "Apple Music tokens verified"
        }

    fun signOutApple() {
        viewModelScope.launch {
            dataStore.edit { prefs ->
                prefs.remove(AppleMusicMediaUserTokenKey)
                prefs.remove(AppleMusicDevTokenKey)
            }
            AppleSignIn.clearWebSession()
            AppleMusicAudioProvider.clearStorefrontCache()
            SourceCheckService.invalidate(AudioSourceType.APPLE)
            LosslessStreamResolver.clearAll()
        }
    }

    val installedAddons: kotlinx.coroutines.flow.StateFlow<List<com.unshoo.pixelmusic.data.addons.InstalledAddon>> =
        com.unshoo.pixelmusic.data.addons.AddonManager.installedAddons

    val checkReports: kotlinx.coroutines.flow.StateFlow<Map<String, com.unshoo.pixelmusic.data.addons.AddonCheckReport>> =
        com.unshoo.pixelmusic.data.addons.AddonManager.checkReports

    fun setSaavnEnabled(enabled: Boolean) {
        viewModelScope.launch {
            dataStore.edit { prefs ->
                prefs[androidx.datastore.preferences.core.booleanPreferencesKey("enable_saavn_streaming")] = enabled
            }
        }
    }

    fun setLocalEnabled(enabled: Boolean) {
        viewModelScope.launch {
            dataStore.edit { prefs ->
                prefs[LocalPlaybackEnabledKey] = enabled
            }
            LosslessStreamResolver.clearAll()
        }
    }

    fun setTelegramEnabled(enabled: Boolean) {
        viewModelScope.launch {
            dataStore.edit { prefs ->
                prefs[TelegramPlaybackEnabledKey] = enabled
            }
            LosslessStreamResolver.clearAll()
        }
    }

    fun setAddonEnabled(addonId: String, enabled: Boolean) {
        viewModelScope.launch {
            if (enabled) {
                dataStore.edit { prefs ->
                    prefs[AddonsEnabledKey] = true
                    prefs[LosslessStreamingEnabledKey] = true
                }
            }
            com.unshoo.pixelmusic.data.addons.AddonManager.setAddonEnabled(context, addonId, enabled)
            LosslessStreamResolver.clearAll()
        }
    }

    fun saveUnifiedOrder(order: List<String>) {
        viewModelScope.launch {
            com.unshoo.pixelmusic.data.addons.AddonManager.saveUnifiedOrder(context, order)
        }
    }

    fun testAddon(addonId: String) =
        withBusy("addon_$addonId") {
            val report = com.unshoo.pixelmusic.data.addons.AddonManager.checkAddon(context, addonId)
            _lastMessage.value = report.summary
        }

    fun refreshAddon(addonId: String) =
        withBusy("addon_$addonId") {
            runCatching {
                val updated = com.unshoo.pixelmusic.data.addons.AddonManager.refreshAddon(context, addonId)
                _lastMessage.value = "Updated " + updated.name + " (v" + updated.version + ")"
            }.onFailure {
                _lastMessage.value = "Refresh failed: " + it.message
            }
        }

    fun removeAddon(addonId: String) {
        viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
            val name = com.unshoo.pixelmusic.data.addons.AddonManager.addonById(addonId)?.name ?: addonId
            com.unshoo.pixelmusic.data.addons.AddonManager.removeAddon(context, addonId)
            _lastMessage.value = "Removed " + name
        }
    }

    fun saveMonochromeCustomInstances(rawLines: String) {
        val cleaned = rawLines
            .lineSequence()
            .map { it.trim().trimEnd('/') }
            .map { line ->
                if (line.isNotEmpty() && !line.startsWith("http://", true) && !line.startsWith("https://", true)) {
                    "https://$line"
                } else {
                    line
                }
            }
            .filter { it.startsWith("http://", true) || it.startsWith("https://", true) }
            .distinct()
            .joinToString("\n")
        viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
            dataStore.edit { prefs ->
                if (cleaned.isBlank()) prefs.remove(MonochromeInstancesKey)
                else prefs[MonochromeInstancesKey] = cleaned
            }
            LosslessStreamResolver.clearAll()
            SourceCheckService.invalidate(AudioSourceType.MONOCHROME)
            _lastMessage.value = "Monochrome mirrors updated"
        }
    }

    fun setPoolEnabled(enabled: Boolean) {
        viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
            dataStore.edit { prefs ->
                prefs[androidx.datastore.preferences.core.booleanPreferencesKey("sourcePoolEnabled")] = enabled
            }
            LosslessStreamResolver.clearAll()
        }
    }

    fun updateAddonSetting(addonId: String, key: String, value: String, forMobileNetwork: Boolean = false) {
        viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
            com.unshoo.pixelmusic.data.addons.AddonManager.updateAddonSetting(context, addonId, key, value, forMobileNetwork)
            LosslessStreamResolver.clearAll()
        }
    }
}
