package com.unshoo.pixelmusic.data.remote.youtube

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.unshoo.pixelmusic.data.model.youtube.Cookies
import com.unshoo.pixelmusic.data.model.youtube.PixelMusicSettings
import kotlinx.serialization.json.Json
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import unshoo.ianshulyadav.pixelmusic.innertube.PlaybackAuthState
import unshoo.ianshulyadav.pixelmusic.innertube.models.AccountInfo

val Context.youtubeDataStore: DataStore<Preferences> by preferencesDataStore(name = Constants.Datastore.NAME)

open class DatastoreRepository(private val context: Context) {
    object PreferenceKeys {
        val COOKIES = stringPreferencesKey(Constants.Datastore.COOKIES_KEY)
        val DATA_SYNC_ID = stringPreferencesKey(Constants.Datastore.DATA_SYNC_ID)
        val UPDATE_CHANNEL = stringPreferencesKey(Constants.Datastore.UPDATE_CHANNEL_KEY)
        val SHOW_PODCAST_PLAYLIST = booleanPreferencesKey(Constants.Datastore.SHOW_PODCAST_PLAYLIST)
        val USE_SPECIAL_LANGUAGE = booleanPreferencesKey(Constants.Datastore.USE_SPECIAL_LANGUAGE)
        val USE_AUDIO_OFFLOAD = booleanPreferencesKey(Constants.Datastore.USE_AUDIO_OFFLOAD)
        val KEEP_SCREEN_ON = booleanPreferencesKey(Constants.Datastore.KEEP_SCREEN_ON)
        val USE_ANIMATED_LYRICS = booleanPreferencesKey(Constants.Datastore.USE_ANIMATED_LYRICS)
        val ANIMATED_LYRICS_BLUR_ENABLED = booleanPreferencesKey(Constants.Datastore.ANIMATED_LYRICS_BLUR_ENABLED)
        val USE_IMMERSIVE_LYRICS = booleanPreferencesKey("use_immersive_lyrics")
        val LYRICS_AUTOHIDE_DELAY = intPreferencesKey("lyrics_autohide_delay")
        val SHOW_PLAYER_FILE_INFO = booleanPreferencesKey("show_player_file_info")
        val PLAYER_THEME_PREFERENCE = stringPreferencesKey("player_theme_preference")
        val COLOR_PALETTE_PREFERENCE = stringPreferencesKey("color_palette_preference")
        val LYRICS_MINIPLAYER_POSITION = stringPreferencesKey("lyrics_miniplayer_position")
        val LYRICS_MINIPLAYER_ALIGNMENT = stringPreferencesKey("lyrics_miniplayer_alignment")
        val USE_IMMERSIVE_LYRICS_STATUS_BAR = booleanPreferencesKey("use_immersive_lyrics_status_bar")
        val AUTO_QUEUE_ENABLED = booleanPreferencesKey("auto_queue_enabled")
        val AVOID_REPETITIVE_SONGS = booleanPreferencesKey("avoid_repetitive_songs")
        val PRELOAD_QUEUE_ENABLED = booleanPreferencesKey("preload_queue_enabled")
        val PRELOAD_QUEUE_SIZE = intPreferencesKey("preload_queue_size")
        val PERSISTENT_QUEUE = stringPreferencesKey("persistent_queue")
        val YT_PAGE_ID = stringPreferencesKey("yt_page_id")
        val YT_USERNAME = stringPreferencesKey("yt_username")
        val YT_HANDLE = stringPreferencesKey("yt_handle")
        val YT_AVATAR_URL = stringPreferencesKey("yt_avatar_url")
        val YT_PREMIUM_STATUS = stringPreferencesKey("yt_premium_status")
        val YT_PREMIUM_ACCOUNT_KEY = stringPreferencesKey("yt_premium_account_key")
        val YT_PREMIUM_CHECKED_AT_MS = longPreferencesKey("yt_premium_checked_at_ms")
        val SYNC_ENABLED = booleanPreferencesKey("sync_enabled")
        val CUSTOM_DOWNLOAD_PATH = stringPreferencesKey("custom_download_path")
    }

    suspend fun <T> save(key: Preferences.Key<T>, value: T) {
        context.youtubeDataStore.edit {
            it[key] = value
        }
    }

    open val settings = context.youtubeDataStore.data.map {
        val updateChannel = it[PreferenceKeys.UPDATE_CHANNEL]?.let { value -> PixelMusicSettings.UpdateChannel.valueOf(value) }
            ?: PixelMusicSettings.UpdateChannel.Stable
        val showPodcastPlaylist = it[PreferenceKeys.SHOW_PODCAST_PLAYLIST] ?: true
        val useSpecialLanguage = it[PreferenceKeys.USE_SPECIAL_LANGUAGE] ?: false
        val useAudioOffload = it[PreferenceKeys.USE_AUDIO_OFFLOAD] ?: false
        val keepScreenOn = it[PreferenceKeys.KEEP_SCREEN_ON] ?: false
        val useAnimatedLyrics = it[PreferenceKeys.USE_ANIMATED_LYRICS] ?: true
        val animatedLyricsBlurEnabled = it[PreferenceKeys.ANIMATED_LYRICS_BLUR_ENABLED] ?: true
        val useImmersiveLyrics = it[PreferenceKeys.USE_IMMERSIVE_LYRICS] ?: true
        val lyricsAutoHideDelay = it[PreferenceKeys.LYRICS_AUTOHIDE_DELAY] ?: 4
        val showPlayerFileInfo = it[PreferenceKeys.SHOW_PLAYER_FILE_INFO] ?: false
        val playerThemePreference = it[PreferenceKeys.PLAYER_THEME_PREFERENCE] ?: "ALBUM_ART"
        val colorPalettePreference = it[PreferenceKeys.COLOR_PALETTE_PREFERENCE] ?: "SAGE"
        val lyricsMiniPlayerPosition = it[PreferenceKeys.LYRICS_MINIPLAYER_POSITION] ?: "TOP"
        val lyricsMiniPlayerAlignment = it[PreferenceKeys.LYRICS_MINIPLAYER_ALIGNMENT] ?: "LEFT"
        val useImmersiveLyricsStatusBar = it[PreferenceKeys.USE_IMMERSIVE_LYRICS_STATUS_BAR] ?: true
        val autoQueueEnabled = it[PreferenceKeys.AUTO_QUEUE_ENABLED] ?: true
        val avoidRepetitiveSongs = it[PreferenceKeys.AVOID_REPETITIVE_SONGS] ?: false
        val preloadQueueEnabled = it[PreferenceKeys.PRELOAD_QUEUE_ENABLED] ?: true
        val preloadQueueSize = it[PreferenceKeys.PRELOAD_QUEUE_SIZE] ?: 5
        val cookies = Cookies(it[PreferenceKeys.COOKIES].orEmpty())
        val dataSyncId = it[PreferenceKeys.DATA_SYNC_ID].orEmpty()

        PixelMusicSettings(
            updateChannel = updateChannel,
            showPodcastPlaylist = showPodcastPlaylist,
            cookies = cookies,
            dataSyncId = dataSyncId,
            pageId = it[PreferenceKeys.YT_PAGE_ID],
            useSpecialLanguage = useSpecialLanguage,
            useAudioOffload = useAudioOffload,
            keepScreenOn = keepScreenOn,
            useAnimatedLyrics = useAnimatedLyrics,
            animatedLyricsBlurEnabled = animatedLyricsBlurEnabled,
            useImmersiveLyrics = useImmersiveLyrics,
            lyricsAutoHideDelay = lyricsAutoHideDelay,
            showPlayerFileInfo = showPlayerFileInfo,
            playerThemePreference = playerThemePreference,
            colorPalettePreference = colorPalettePreference,
            lyricsMiniPlayerPosition = lyricsMiniPlayerPosition,
            lyricsMiniPlayerAlignment = lyricsMiniPlayerAlignment,
            useImmersiveLyricsStatusBar = useImmersiveLyricsStatusBar,
            autoQueueEnabled = autoQueueEnabled,
            avoidRepetitiveSongs = avoidRepetitiveSongs,
            preloadQueueEnabled = preloadQueueEnabled,
            preloadQueueSize = preloadQueueSize
        )
    }

    val cookies = context.youtubeDataStore.data.map {
        Cookies(it[PreferenceKeys.COOKIES] ?: "")
    }

    val dataSyncId = context.youtubeDataStore.data.map {
        it[PreferenceKeys.DATA_SYNC_ID] ?: ""
    }

    val youtubeSession = context.youtubeDataStore.data.map {
        PlaybackAuthState(cookie = it[PreferenceKeys.COOKIES], dataSyncId = it[PreferenceKeys.DATA_SYNC_ID],
            pageId = it[PreferenceKeys.YT_PAGE_ID]).normalized()
    }

    val ytUsername = context.youtubeDataStore.data.map {
        it[PreferenceKeys.YT_USERNAME] ?: ""
    }

    val ytHandle = context.youtubeDataStore.data.map {
        it[PreferenceKeys.YT_HANDLE] ?: ""
    }

    val ytAvatarUrl = context.youtubeDataStore.data.map {
        it[PreferenceKeys.YT_AVATAR_URL] ?: ""
    }

    val ytPremiumState = context.youtubeDataStore.data.map {
        Triple(
            it[PreferenceKeys.YT_PREMIUM_ACCOUNT_KEY].orEmpty(),
            it[PreferenceKeys.YT_PREMIUM_STATUS].orEmpty(),
            it[PreferenceKeys.YT_PREMIUM_CHECKED_AT_MS] ?: 0L,
        )
    }

    suspend fun saveYtPremiumState(accountKey: String, status: String, checkedAtMs: Long) {
        context.youtubeDataStore.edit {
            it[PreferenceKeys.YT_PREMIUM_ACCOUNT_KEY] = accountKey
            it[PreferenceKeys.YT_PREMIUM_STATUS] = status
            it[PreferenceKeys.YT_PREMIUM_CHECKED_AT_MS] = checkedAtMs
        }
    }

    val syncEnabled = context.youtubeDataStore.data.map {
        it[PreferenceKeys.SYNC_ENABLED] ?: true
    }

    val customDownloadPath = context.youtubeDataStore.data.map {
        it[PreferenceKeys.CUSTOM_DOWNLOAD_PATH] ?: ""
    }

    private val inactiveKey = stringPreferencesKey("yt_inactive_accounts")

    private fun Preferences.inactive(): List<SavedYouTubeAccount> =
        this[inactiveKey]?.let { Json.decodeFromString<List<SavedYouTubeAccount>>(it) }.orEmpty()

    private fun Preferences.active(): SavedYouTubeAccount? = SavedYouTubeAccount(
        this[PreferenceKeys.COOKIES].orEmpty(), this[PreferenceKeys.DATA_SYNC_ID].orEmpty(),
        this[PreferenceKeys.YT_USERNAME].orEmpty(), this[PreferenceKeys.YT_HANDLE].orEmpty(),
        this[PreferenceKeys.YT_AVATAR_URL].orEmpty(), id = "active", pageId = this[PreferenceKeys.YT_PAGE_ID]
    ).takeIf { it.session().hasLoginCookie }

    internal val channelLabels = context.youtubeDataStore.data.map { prefs ->
        listOfNotNull(prefs.active()?.label()) + prefs.inactive().map { it.label() }
    }

    internal suspend fun savedSession(id: String): PlaybackAuthState? {
        val prefs = context.youtubeDataStore.data.first()
        return if (id == "active") prefs.active()?.session() else prefs.inactive().find { it.id == id }?.session()
    }

    internal suspend fun forgetChannel(id: String) {
        context.youtubeDataStore.edit { prefs ->
            prefs[inactiveKey] = Json.encodeToString(prefs.inactive().filterNot { it.id == id })
        }
    }

    suspend fun saveYouTubeSession(cookies: Cookies, dataSyncId: String, profile: AccountInfo? = null, pageId: String? = null) {
        context.youtubeDataStore.edit {
            val next = SavedYouTubeAccount(cookies.raw, dataSyncId, profile?.name.orEmpty(),
                profile?.channelHandle.orEmpty(), profile?.thumbnailUrl.orEmpty(), pageId = pageId)
            val previous = it.active()?.let { active ->
                SavedYouTubeAccount(active.cookie, active.syncId, active.name, active.handle, active.avatar, pageId = active.pageId)
            }
            it[inactiveKey] = Json.encodeToString(next.inactiveAfterSwitch(previous, it.inactive()))
            it[PreferenceKeys.COOKIES] = cookies.toRawCookie()
            it[PreferenceKeys.DATA_SYNC_ID] = dataSyncId
            if (pageId == null) it.remove(PreferenceKeys.YT_PAGE_ID) else it[PreferenceKeys.YT_PAGE_ID] = pageId
            it[PreferenceKeys.YT_USERNAME] = profile?.name.orEmpty()
            it[PreferenceKeys.YT_HANDLE] = profile?.channelHandle.orEmpty()
            it[PreferenceKeys.YT_AVATAR_URL] = profile?.thumbnailUrl.orEmpty()
            it.remove(PreferenceKeys.YT_PREMIUM_ACCOUNT_KEY)
            it.remove(PreferenceKeys.YT_PREMIUM_STATUS)
            it.remove(PreferenceKeys.YT_PREMIUM_CHECKED_AT_MS)
        }
    }

    // A refresh started before logout or a channel switch must not overwrite the new profile.
    suspend fun refreshYouTubeProfile(session: PlaybackAuthState, profile: AccountInfo) {
        context.youtubeDataStore.edit {
            val stored = PlaybackAuthState(
                cookie = it[PreferenceKeys.COOKIES],
                dataSyncId = it[PreferenceKeys.DATA_SYNC_ID],
                pageId = it[PreferenceKeys.YT_PAGE_ID],
            ).normalized()
            if (!stored.sameAccountAs(session)) return@edit
            it[PreferenceKeys.YT_USERNAME] = profile.name
            it[PreferenceKeys.YT_HANDLE] = profile.channelHandle.orEmpty()
            it[PreferenceKeys.YT_AVATAR_URL] = profile.thumbnailUrl.orEmpty()
        }
    }

    suspend fun saveSyncEnabled(enabled: Boolean) {
        context.youtubeDataStore.edit {
            it[PreferenceKeys.SYNC_ENABLED] = enabled
        }
    }

    suspend fun saveCustomDownloadPath(path: String) {
        context.youtubeDataStore.edit {
            it[PreferenceKeys.CUSTOM_DOWNLOAD_PATH] = path
        }
    }

    suspend fun getPersistentQueue(): String {
        return context.youtubeDataStore.data.first()[PreferenceKeys.PERSISTENT_QUEUE] ?: ""
    }

    suspend fun savePersistentQueue(json: String) {
        context.youtubeDataStore.edit {
            it[PreferenceKeys.PERSISTENT_QUEUE] = json
        }
    }
}
