package com.unshoo.pixelmusic.data.spotify

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import timber.log.Timber
import java.nio.ByteBuffer
import java.nio.ByteOrder
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class SpotifyAuthRepository @Inject constructor(
    private val okHttpClient: OkHttpClient,
    private val spotifyPreferences: SpotifyPreferences,
) {
    private val json = Json {
        ignoreUnknownKeys = true
        coerceInputValues = true
        encodeDefaults = true
    }

    private val clientTokenMutex = Mutex()
    private val personalTokenMutex = Mutex()

    suspend fun getClientToken(): String? = clientTokenMutex.withLock {
        withContext(Dispatchers.IO) {
            spotifyPreferences.checkSpotifyCooldown()
            val expiresAt = spotifyPreferences.getClientTokenExpires()
            val now = System.currentTimeMillis()
            val cached = spotifyPreferences.getClientToken()?.takeIf { expiresAt > now }

            if (!cached.isNullOrBlank() && now < expiresAt - EXPIRY_GRACE_MS) {
                return@withContext cached
            }

            try {
                val deviceId = spotifyPreferences.getOrCreateDeviceId()
                val reqBytes = json.encodeToString(
                    SpotifyClientTokenRequest(
                        clientData = SpotifyClientTokenRequest.ClientData(
                            clientVersion = SPOTIFY_APP_VERSION,
                            clientId = SPOTIFY_CLIENT_ID,
                            jsSdkData = SpotifyClientTokenRequest.ClientData.JsSdkData(
                                deviceBrand = "Apple",
                                deviceModel = "unknown",
                                os = "macos",
                                osVersion = "10.15.7",
                                deviceId = deviceId,
                                deviceType = "computer",
                            ),
                        ),
                    ),
                ).toByteArray(Charsets.UTF_8)
                val reqBody = reqBytes.toRequestBody("application/json".toMediaType())

                val request = Request.Builder()
                    .url(CLIENT_TOKEN_URL)
                    .header("User-Agent", CLIENT_TOKEN_UA)
                    .header("Content-Type", "application/json")
                    .header("Accept", "application/json")
                    .post(reqBody)
                    .build()

                okHttpClient.newCall(request).execute().use { response ->
                    spotifyPreferences.checkSpotifyResponse(response)
                    if (!response.isSuccessful) {
                        Timber.w("SpotifyAuth: client token HTTP %d", response.code)
                        return@withContext cached
                    }
                    val bodyString = response.body.string()
                    val result = json.decodeFromString<SpotifyClientTokenResponse>(bodyString)
                    val token = result.grantedToken?.token
                    if (!token.isNullOrBlank()) {
                        val expiresAfterSec = result.grantedToken.expiresAfterSeconds ?: 7200L
                        val expireMs = System.currentTimeMillis() + (expiresAfterSec * 1000L)
                        spotifyPreferences.saveClientToken(token, expireMs)
                        Timber.d("SpotifyAuth: acquired fresh client token")
                        return@withContext token
                    }
                }
            } catch (e: Exception) {
                if (e is SpotifySyncStopped || e is kotlinx.coroutines.CancellationException) throw e
                Timber.w("SpotifyAuth: failed to fetch client token: %s", e.message)
            }
            cached
        }
    }

    suspend fun getPersonalToken(): String? = personalTokenMutex.withLock {
        withContext(Dispatchers.IO) {
            spotifyPreferences.checkSpotifyCooldown()
            val spdc = spotifyPreferences.getSpdc()
            if (spdc.isNullOrBlank()) {
                return@withContext null
            }

            val expiresAt = spotifyPreferences.getPersonalTokenExpires()
            val now = System.currentTimeMillis()
            val cached = spotifyPreferences.getPersonalToken()?.takeIf { expiresAt > now }

            if (!cached.isNullOrBlank() && now < expiresAt - EXPIRY_GRACE_MS) {
                return@withContext cached
            }

            try {
                val totp = computeTotp(spdc) ?: return@withContext cached

                val transport = requestPersonalToken(spdc, totp, REASON_TRANSPORT)
                val init = if (transport.isUsable()) {
                    null
                } else {
                    requestPersonalToken(spdc, totp, REASON_INIT)
                }

                val chosen = listOfNotNull(transport, init).firstOrNull { it.isUsable() }
                if (chosen == null) {
                    if (transport?.isAnonymous == true || init?.isAnonymous == true) {
                        Timber.w("SpotifyAuth: session returned anonymous; cookie may need re-login")
                    }
                    return@withContext cached
                }

                val accessToken = chosen.accessToken.orEmpty()
                val expiresMs = chosen.accessTokenExpirationTimestampMs
                    ?: (System.currentTimeMillis() + 3600_000L)
                spotifyPreferences.savePersonalToken(accessToken, expiresMs)
                Timber.d("SpotifyAuth: acquired fresh personal token")
                accessToken
            } catch (e: Exception) {
                if (e is SpotifySyncStopped || e is kotlinx.coroutines.CancellationException) throw e
                Timber.w("SpotifyAuth: failed personal token handshake: %s", e.message)
                cached
            }
        }
    }

    private fun SpotifyPersonalTokenResponse?.isUsable(): Boolean {
        val response = this ?: return false
        val token = response.accessToken ?: return false
        return response.isAnonymous != true && token.length >= MIN_PERSONAL_TOKEN_LENGTH
    }

    private data class Totp(val otpClient: String, val otpServer: String, val version: Int)

    private fun generateOtp(secretKeyBytes: ByteArray, timestampSeconds: Long): String {
        val counter = timestampSeconds / 30L
        val counterBytes = ByteBuffer.allocate(8).order(ByteOrder.BIG_ENDIAN).putLong(counter).array()

        val mac = Mac.getInstance("HmacSHA1")
        mac.init(SecretKeySpec(secretKeyBytes, "HmacSHA1"))
        val hmacResult = mac.doFinal(counterBytes)

        val offset = hmacResult[hmacResult.size - 1].toInt() and 0x0F
        val binary = ((hmacResult[offset].toInt() and 0x7F) shl 24) or
            ((hmacResult[offset + 1].toInt() and 0xFF) shl 16) or
            ((hmacResult[offset + 2].toInt() and 0xFF) shl 8) or
            (hmacResult[offset + 3].toInt() and 0xFF)

        return (binary % 1_000_000).toString().padStart(6, '0')
    }

    private suspend fun computeTotp(spdc: String): Totp? {
        val secret = readSecret() ?: return null
        val version = secret.version
        val plainBytes = secret.value.map { it.code }

        val secretKeyString = buildString {
            for ((index, byteVal) in plainBytes.withIndex()) {
                val decoded = byteVal xor ((index % 33) + 9)
                append(decoded.toString())
            }
        }
        val secretKeyBytes = secretKeyString.toByteArray(Charsets.US_ASCII)

        val serverTimeRequest = Request.Builder()
            .url(SERVER_TIME_URL)
            .header("User-Agent", USER_AGENT)
            .header("Cookie", "sp_dc=$spdc")
            .header("App-platform", "WebPlayer")
            .header("Spotify-App-Version", SPOTIFY_APP_VERSION)
            .header("Origin", SPOTIFY_ORIGIN)
            .header("Referer", "$SPOTIFY_ORIGIN/")
            .header("Accept", "application/json")
            .build()

        val serverTimeSeconds = okHttpClient.newCall(serverTimeRequest).execute().use { res ->
            spotifyPreferences.checkSpotifyResponse(res)
            if (res.isSuccessful) {
                json.decodeFromString<SpotifyServerTimeResponse>(res.body.string()).serverTime
            } else {
                null
            }
        } ?: (System.currentTimeMillis() / 1000L)

        val clientTimeSeconds = System.currentTimeMillis() / 1000L
        val otpClient = generateOtp(secretKeyBytes, clientTimeSeconds)
        val otpServer = generateOtp(secretKeyBytes, serverTimeSeconds)
        return Totp(otpClient, otpServer, version)
    }

    private suspend fun readSecret(): SpotifyWebPlayer.Secret? {
        val script = SpotifyWebPlayer.script(okHttpClient)
        val fromPlayer = script?.let { SpotifyWebPlayer.secrets(it).firstOrNull() }
        if (fromPlayer != null) {
            Timber.d("SpotifyAuth: TOTP secret read from web player (v%d)", fromPlayer.version)
            return fromPlayer
        }
        return readPublishedSecret()
    }

    private suspend fun readPublishedSecret(): SpotifyWebPlayer.Secret? {
        val secretsRequest = Request.Builder()
            .url(SECRETS_DICT_URL)
            .header("User-Agent", USER_AGENT)
            .build()

        val secretsMap: Map<String, List<Int>> = okHttpClient.newCall(secretsRequest).execute().use { res ->
            if (!res.isSuccessful) {
                Timber.w("SpotifyAuth: failed to fetch secretDict HTTP %d", res.code)
                return null
            }
            json.decodeFromString(res.body.string())
        }

        val latestVersion = secretsMap.keys.maxByOrNull { it.toIntOrNull() ?: 0 } ?: return null
        val cipherBytes = secretsMap[latestVersion] ?: return null
        val version = latestVersion.toIntOrNull() ?: return null
        Timber.d("SpotifyAuth: falling back to published TOTP secret (v%d)", version)
        return SpotifyWebPlayer.Secret(String(cipherBytes.map { it.toChar() }.toCharArray()), version)
    }

    private suspend fun requestPersonalToken(
        spdc: String,
        totp: Totp,
        reason: String,
    ): SpotifyPersonalTokenResponse? {
        val tokenUrl = "$SESSION_TOKEN_URL?reason=$reason&productType=web-player" +
            "&totp=${totp.otpClient}&totpServer=${totp.otpServer}&totpVer=${totp.version}"

        val tokenRequest = Request.Builder()
            .url(tokenUrl)
            .header("User-Agent", USER_AGENT)
            .header("Accept", "application/json")
            .header("Cookie", "sp_dc=$spdc")
            .header("App-platform", "WebPlayer")
            .header("Spotify-App-Version", SPOTIFY_APP_VERSION)
            .header("Origin", SPOTIFY_ORIGIN)
            .header("Referer", "$SPOTIFY_ORIGIN/")
            .build()

        return okHttpClient.newCall(tokenRequest).execute().use { res ->
            spotifyPreferences.checkSpotifyResponse(res)
            if (!res.isSuccessful) {
                Timber.w("SpotifyAuth: personal token (%s) HTTP %d", reason, res.code)
                return@use null
            }
            runCatching {
                json.decodeFromString<SpotifyPersonalTokenResponse>(res.body.string())
            }.getOrNull()
        }
    }

    private companion object {
        const val EXPIRY_GRACE_MS = 60_000L

        const val CLIENT_TOKEN_URL = "https://clienttoken.spotify.com/v1/clienttoken"
        const val SECRETS_DICT_URL = "https://raw.githubusercontent.com/xyloflake/spot-secrets-go/refs/heads/main/secrets/secretDict.json"
        const val SERVER_TIME_URL = "https://open.spotify.com/api/server-time"
        const val SESSION_TOKEN_URL = "https://open.spotify.com/api/token"

        const val REASON_TRANSPORT = "transport"
        const val REASON_INIT = "init"

        const val MIN_PERSONAL_TOKEN_LENGTH = 100

        const val SPOTIFY_ORIGIN = "https://open.spotify.com"
        const val SPOTIFY_APP_VERSION = "1.2.62.476.g2ad6e7f3"
        const val SPOTIFY_CLIENT_ID = "d8a5ed958d274c2e8ee717e6a4b0971d"

        const val USER_AGENT = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0.0.0 Safari/537.36"
        const val CLIENT_TOKEN_UA = "Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/135.0.0.0 Safari/537.36"
    }
}
