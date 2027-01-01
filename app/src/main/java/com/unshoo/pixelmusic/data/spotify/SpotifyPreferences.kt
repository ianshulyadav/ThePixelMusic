package com.unshoo.pixelmusic.data.spotify

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import com.unshoo.pixelmusic.data.preferences.CANVAS_MODE_ACCOUNT
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.io.IOException
import java.security.KeyStore
import java.util.UUID
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import javax.inject.Inject
import javax.inject.Singleton

internal val PROFILE_PENDING_KEY = booleanPreferencesKey("spotify_profile_pending")

internal suspend fun DataStore<Preferences>.claimPendingProfile(): Boolean {
    var claimed = false
    edit { prefs ->
        // Multiple Accounts observers can see the same event. Read and consume it atomically.
        claimed = prefs[PROFILE_PENDING_KEY] == true
        if (claimed) prefs.remove(PROFILE_PENDING_KEY)
    }
    return claimed
}

private val Context.spotifyDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "spotify_session_prefs",
)

/**
 * Stores Spotify session credentials on-device using DataStore with Android Keystore
 * AES-256-GCM encryption for the `sp_dc` cookie and bearer tokens.
 */
@Singleton
class SpotifyPreferences @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    private val dataStore: DataStore<Preferences> get() = context.spotifyDataStore

    private val prefsFlow: Flow<Preferences> = dataStore.data.catch { e ->
        if (e is IOException) emit(emptyPreferences()) else throw e
    }

    val spdc: Flow<String?> = prefsFlow.map { prefs ->
        prefs[SP_DC_KEY]?.let(::decrypt)?.takeIf { it.isNotBlank() }
    }

    val personalToken: Flow<String?> = prefsFlow.map { prefs ->
        prefs[PERSONAL_TOKEN_KEY]?.let(::decrypt)?.takeIf { it.isNotBlank() }
    }

    val personalTokenExpires: Flow<Long> = prefsFlow.map { prefs ->
        prefs[PERSONAL_TOKEN_EXPIRES_KEY] ?: 0L
    }

    val clientToken: Flow<String?> = prefsFlow.map { prefs ->
        prefs[CLIENT_TOKEN_KEY]?.let(::decrypt)?.takeIf { it.isNotBlank() }
    }

    val clientTokenExpires: Flow<Long> = prefsFlow.map { prefs ->
        prefs[CLIENT_TOKEN_EXPIRES_KEY] ?: 0L
    }

    val isConnected: Flow<Boolean> = prefsFlow.map { prefs ->
        !prefs[SP_DC_KEY].isNullOrBlank() && !prefs[PERSONAL_TOKEN_KEY].isNullOrBlank()
    }

    val syncAccount: Flow<String?> = prefsFlow.map { prefs ->
        if (prefs[SP_DC_KEY].isNullOrBlank() || prefs[PERSONAL_TOKEN_KEY].isNullOrBlank() ||
            prefs[SYNC_PLAYLISTS_LIKES_KEY] == false) null
        else prefs[SYNC_ACCOUNT_KEY] ?: "existing"
    }

    val needsProfile: Flow<Boolean> = prefsFlow.map { it[PROFILE_PENDING_KEY] == true }

    suspend fun markProfilePending() {
        dataStore.edit { it[PROFILE_PENDING_KEY] = true }
    }

    suspend fun claimProfileLookup(): Boolean = dataStore.claimPendingProfile()

    val displayName: Flow<String?> = prefsFlow.map { prefs ->
        prefs[DISPLAY_NAME_KEY]?.trim()?.takeIf { it.isNotBlank() }
    }

    val avatarUrl: Flow<String?> = prefsFlow.map { prefs ->
        prefs[AVATAR_URL_KEY]?.trim()?.takeIf { it.isNotBlank() }
    }

    val deviceId: Flow<String> = prefsFlow.map { prefs ->
        prefs[DEVICE_ID_KEY].orEmpty()
    }

    val syncPlaylistsAndLikes: Flow<Boolean> = prefsFlow.map { prefs ->
        prefs[SYNC_PLAYLISTS_LIKES_KEY] ?: true
    }

    val seedingEnabled: Flow<Boolean> = prefsFlow.map { prefs ->
        prefs[SEEDING_ENABLED_KEY] ?: false
    }

    val lyricsEnabled: Flow<Boolean> = prefsFlow.map { prefs ->
        prefs[LYRICS_ENABLED_KEY] ?: true
    }

    // The Accounts switch overrides the last API selection. Turning it off restores that selection.
    fun canvasMode(apiMode: Flow<String>): Flow<String> =
        combine(apiMode, canvasEnabled) { mode, account -> if (account) CANVAS_MODE_ACCOUNT else mode }

    val canvasEnabled: Flow<Boolean> = prefsFlow.map { prefs ->
        prefs[CANVAS_ENABLED_KEY] ?: false
    }

    suspend fun spotifyRetryAt(): Long = prefsFlow.first()[RETRY_AT_KEY] ?: 0L

    suspend fun deferSpotifyUntil(time: Long) {
        dataStore.edit { it[RETRY_AT_KEY] = maxOf(it[RETRY_AT_KEY] ?: 0L, time) }
    }

    suspend fun getSpdc(): String? = spdc.first()
    suspend fun getPersonalToken(): String? = personalToken.first()
    suspend fun getPersonalTokenExpires(): Long = personalTokenExpires.first()
    suspend fun getClientToken(): String? = clientToken.first()
    suspend fun getClientTokenExpires(): Long = clientTokenExpires.first()
    suspend fun getDisplayName(): String? = displayName.first()
    suspend fun getAvatarUrl(): String? = avatarUrl.first()

    suspend fun saveDisplayName(name: String?) {
        val clean = name?.trim()?.takeIf { it.isNotBlank() }
        dataStore.edit { prefs ->
            if (clean == null) {
                prefs.remove(DISPLAY_NAME_KEY)
            } else {
                prefs[DISPLAY_NAME_KEY] = clean
            }
        }
    }

    suspend fun saveAvatarUrl(url: String?) {
        val clean = url?.trim()?.takeIf { it.isNotBlank() }
        dataStore.edit { prefs ->
            if (clean == null) {
                prefs.remove(AVATAR_URL_KEY)
            } else {
                prefs[AVATAR_URL_KEY] = clean
            }
        }
    }

    suspend fun setSyncPlaylistsAndLikes(enabled: Boolean) {
        dataStore.edit { it[SYNC_PLAYLISTS_LIKES_KEY] = enabled }
    }

    suspend fun setSeedingEnabled(enabled: Boolean) {
        dataStore.edit { it[SEEDING_ENABLED_KEY] = enabled }
    }

    suspend fun setLyricsEnabled(enabled: Boolean) {
        dataStore.edit { it[LYRICS_ENABLED_KEY] = enabled }
    }

    suspend fun setCanvasEnabled(enabled: Boolean) {
        dataStore.edit { it[CANVAS_ENABLED_KEY] = enabled }
    }

    suspend fun getOrCreateDeviceId(): String {
        deviceId.first().takeIf { it.isNotBlank() }?.let { return it }
        val generated = UUID.randomUUID().toString()
        dataStore.edit { prefs ->
            val stored = prefs[DEVICE_ID_KEY]
            if (stored.isNullOrBlank()) prefs[DEVICE_ID_KEY] = generated
        }
        return deviceId.first().ifBlank { generated }
    }

    suspend fun saveSpdc(spdcValue: String) {
        val clean = spdcValue.trim().let {
            if (it.startsWith("sp_dc=")) it.substringAfter("sp_dc=").substringBefore(";") else it
        }
        val encrypted = encrypt(clean)
        dataStore.edit { prefs ->
            prefs[SP_DC_KEY] = encrypted
            prefs[SYNC_ACCOUNT_KEY] = UUID.randomUUID().toString()
            prefs.remove(PROFILE_PENDING_KEY)
            prefs.remove(PERSONAL_TOKEN_KEY)
            prefs.remove(PERSONAL_TOKEN_EXPIRES_KEY)
            prefs.remove(DISPLAY_NAME_KEY)
            prefs.remove(AVATAR_URL_KEY)
        }
    }

    suspend fun savePersonalToken(token: String, expiresAtMs: Long) {
        val encrypted = encrypt(token)
        dataStore.edit { prefs ->
            prefs[PERSONAL_TOKEN_KEY] = encrypted
            prefs[PERSONAL_TOKEN_EXPIRES_KEY] = expiresAtMs
        }
    }

    suspend fun saveClientToken(token: String, expiresAtMs: Long) {
        val encrypted = encrypt(token)
        dataStore.edit { prefs ->
            prefs[CLIENT_TOKEN_KEY] = encrypted
            prefs[CLIENT_TOKEN_EXPIRES_KEY] = expiresAtMs
        }
    }

    suspend fun clearUnverifiedSession() {
        dataStore.edit { prefs ->
            if (prefs[PERSONAL_TOKEN_KEY].isNullOrBlank()) prefs.remove(SP_DC_KEY)
        }
    }

    suspend fun clearConnection() {
        dataStore.edit { prefs ->
            prefs.remove(SP_DC_KEY)
            prefs.remove(PROFILE_PENDING_KEY)
            prefs.remove(PERSONAL_TOKEN_KEY)
            prefs.remove(PERSONAL_TOKEN_EXPIRES_KEY)
            prefs.remove(CLIENT_TOKEN_KEY)
            prefs.remove(CLIENT_TOKEN_EXPIRES_KEY)
            prefs.remove(DISPLAY_NAME_KEY)
            prefs.remove(AVATAR_URL_KEY)
        }
    }

    private fun getOrCreateKey(): SecretKey {
        val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        val existing = keyStore.getKey(KEY_ALIAS, null) as? SecretKey
        if (existing != null) return existing

        val keyGen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
        keyGen.init(
            KeyGenParameterSpec.Builder(
                KEY_ALIAS,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build(),
        )
        return keyGen.generateKey()
    }

    private fun encrypt(plaintext: String): String {
        return runCatching {
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKey())
            val iv = cipher.iv
            val ciphertext = cipher.doFinal(plaintext.toByteArray(Charsets.UTF_8))
            val combined = ByteArray(iv.size + ciphertext.size)
            System.arraycopy(iv, 0, combined, 0, iv.size)
            System.arraycopy(ciphertext, 0, combined, iv.size, ciphertext.size)
            "$ENC_PREFIX${Base64.encodeToString(combined, Base64.NO_WRAP)}"
        }.getOrElse { plaintext }
    }

    private fun decrypt(stored: String): String? {
        if (!stored.startsWith(ENC_PREFIX)) return stored
        return runCatching {
            val raw = Base64.decode(stored.removePrefix(ENC_PREFIX), Base64.NO_WRAP)
            if (raw.size <= GCM_IV_LENGTH) return null
            val iv = raw.copyOfRange(0, GCM_IV_LENGTH)
            val ciphertext = raw.copyOfRange(GCM_IV_LENGTH, raw.size)
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, getOrCreateKey(), GCMParameterSpec(128, iv))
            String(cipher.doFinal(ciphertext), Charsets.UTF_8)
        }.getOrNull()
    }

    private companion object {
        const val ANDROID_KEYSTORE = "AndroidKeyStore"
        const val KEY_ALIAS = "pixelmusic_spotify_session_key"
        const val TRANSFORMATION = "AES/GCM/NoPadding"
        const val GCM_IV_LENGTH = 12
        const val ENC_PREFIX = "enc:v1:"

        val SYNC_ACCOUNT_KEY = stringPreferencesKey("spotify_sync_account")
        val RETRY_AT_KEY = longPreferencesKey("spotify_retry_at")
        val SP_DC_KEY = stringPreferencesKey("spotify_sp_dc")
        val PERSONAL_TOKEN_KEY = stringPreferencesKey("spotify_personal_token")
        val PERSONAL_TOKEN_EXPIRES_KEY = longPreferencesKey("spotify_personal_token_expires")
        val CLIENT_TOKEN_KEY = stringPreferencesKey("spotify_client_token")
        val CLIENT_TOKEN_EXPIRES_KEY = longPreferencesKey("spotify_client_token_expires")
        val DISPLAY_NAME_KEY = stringPreferencesKey("spotify_display_name")
        val AVATAR_URL_KEY = stringPreferencesKey("spotify_avatar_url")
        val DEVICE_ID_KEY = stringPreferencesKey("spotify_device_id")
        val SYNC_PLAYLISTS_LIKES_KEY = booleanPreferencesKey("spotify_sync_playlists_likes")
        val SEEDING_ENABLED_KEY = booleanPreferencesKey("spotify_seeding_enabled")
        val LYRICS_ENABLED_KEY = booleanPreferencesKey("spotify_lyrics_enabled")
        val CANVAS_ENABLED_KEY = booleanPreferencesKey("spotify_canvas_enabled")
    }
}
