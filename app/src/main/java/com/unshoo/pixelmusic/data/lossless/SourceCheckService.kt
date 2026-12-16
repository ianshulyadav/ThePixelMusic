/*
 * Ported from ArchiveTune (2026) — © Rukamori, GPL-3.0 (ui/screens/settings/SourceCheckService.kt).
 *
 * Health probes behind the "Check source" buttons in Settings → Lossless Sources. The Qobuz-backup,
 * Amazon, JioSaavn and YouTube probes were not ported (no resolver for the first two in this app;
 * JioSaavn/YouTube have their own paths in PixelMusic). A Source Pool feed probe was added.
 */

package com.unshoo.pixelmusic.data.lossless

import android.content.Context
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.ProgressiveMediaSource
import com.unshoo.pixelmusic.data.addons.MonochromeInstancePool
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.runInterruptible
import kotlinx.coroutines.withTimeoutOrNull
import com.unshoo.pixelmusic.data.lossless.applemusic.AppleMusicAudioProvider
import com.unshoo.pixelmusic.data.lossless.constants.AppleMusicMediaUserTokenKey
import com.unshoo.pixelmusic.data.lossless.constants.AudioSourceType
import com.unshoo.pixelmusic.data.lossless.deezer.DeezerAudioProvider
import com.unshoo.pixelmusic.data.lossless.pool.PoolAccountManager
import com.unshoo.pixelmusic.data.lossless.qobuz.QobuzAudioProvider
import com.unshoo.pixelmusic.data.lossless.qobuz.QobuzToken
import com.unshoo.pixelmusic.data.lossless.tidal.TidalAccountManager
import com.unshoo.pixelmusic.data.lossless.tidal.TidalAudioProvider
import com.unshoo.pixelmusic.data.lossless.tidal.TidalInstanceHealthManager
import com.unshoo.pixelmusic.data.preferences.dataStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withContext

/**
 * Verdict of a source health probe. Distinct from a boolean so the row (and the result dialog)
 * can tell "structurally cannot play in this build" (UNSUPPORTED) apart from "down right now"
 * (UNREACHABLE) and "nothing configured" (NOT_CONFIGURED) — those need completely different advice.
 */
enum class SourceCheckStatus {
    READY,
    DEGRADED,
    NOT_CONFIGURED,
    UNSUPPORTED,
    UNREACHABLE,
}

data class SourceCheckResult(
    val status: SourceCheckStatus,
    val summary: String,
    val checkedAtMs: Long = System.currentTimeMillis(),
) {
    val healthy: Boolean get() = status == SourceCheckStatus.READY
}

object SourceCheckService {
    private val _results = MutableStateFlow<Map<AudioSourceType, SourceCheckResult>>(emptyMap())

    /** Last verdict per source — survives recomposition, navigation and re-checks. */
    val results: StateFlow<Map<AudioSourceType, SourceCheckResult>> = _results.asStateFlow()

    private val _poolResult = MutableStateFlow<SourceCheckResult?>(null)

    /** Last verdict of the Source Pool feed probe. */
    val poolResult: StateFlow<SourceCheckResult?> = _poolResult.asStateFlow()

    fun invalidate(source: AudioSourceType) {
        _results.update { it - source }
    }

    fun cachedResult(source: AudioSourceType): SourceCheckResult? = _results.value[source]

    suspend fun check(source: AudioSourceType, context: Context): SourceCheckResult {
        val result =
            withContext(Dispatchers.IO) {
                when (source) {
                    AudioSourceType.ADDON ->
                        SourceCheckResult(
                            status = SourceCheckStatus.READY,
                            summary = "Managed individually in Developer Options -> Addons.",
                        )
                    AudioSourceType.MONOCHROME -> checkMonochrome(context)
                    AudioSourceType.TIDAL -> checkTidal(context)
                    AudioSourceType.QOBUZ -> checkQobuz(context)
                    AudioSourceType.DEEZER -> checkDeezer(context)
                    AudioSourceType.APPLE -> checkAppleMusic(context)
                    AudioSourceType.AMAZON ->
                        SourceCheckResult(
                            status = SourceCheckStatus.UNSUPPORTED,
                            summary = "Amazon Music serves CENC-protected audio and no decryption step is shipped, " +
                                "so pooled Amazon accounts are parsed but never used for playback (same as ArchiveTune).",
                        )
                    AudioSourceType.QOBUZ_BACKUP ->
                        SourceCheckResult(
                            status = SourceCheckStatus.UNSUPPORTED,
                            summary = "The Qobuz community backup relay was not ported into PixelMusic.",
                        )
                    AudioSourceType.JIOSAAVN -> checkSaavn()
                    AudioSourceType.YOUTUBE ->
                        SourceCheckResult(
                            status = SourceCheckStatus.READY,
                            summary = "YouTube stream resolver active (fallback destination).",
                        )
                }
            }
        _results.update { it + (source to result) }
        return result
    }

    /** Probes the ArchivePool feed with the key currently in force and refreshes the account cache. */
    suspend fun checkPool(context: Context): SourceCheckResult {
        val result =
            withContext(Dispatchers.IO) {
                when {
                    !PoolAccountManager.isEnabled ->
                        SourceCheckResult(
                            status = SourceCheckStatus.NOT_CONFIGURED,
                            summary = "No Source Pool URL configured (SOURCE_PROVIDER_URL is blank and no runtime URL was entered).",
                        )
                    !PoolAccountManager.hasReadKey ->
                        SourceCheckResult(
                            status = SourceCheckStatus.NOT_CONFIGURED,
                            summary = "No Source Pool API key. Create a read key (atp_…) in the pool dashboard and paste it above, " +
                                "or bake it into the build via SOURCE_PROVIDER_KEY in local.properties.",
                        )
                    else -> {
                        val ok = runCatching { PoolAccountManager.refresh(context, force = true) }.getOrDefault(false)
                        val counts =
                            "tidal=${PoolAccountManager.tidalAccounts().size} " +
                                "qobuz=${PoolAccountManager.qobuzAccounts().size} " +
                                "deezer=${PoolAccountManager.deezerAccounts().size} " +
                                "apple=${PoolAccountManager.appleMusicAccounts().size} " +
                                "amazon=${PoolAccountManager.amazonAccounts().size}"
                        val error = PoolAccountManager.lastFeedError
                        val poolDisplay = PoolAccountManager.baseUrlOrNull
                            ?.takeUnless { it.contains("archivepool.vercel", ignoreCase = true) }
                            ?.let { "at $it" }
                            ?: ""
                        when {
                            error != null && !ok ->
                                SourceCheckResult(SourceCheckStatus.UNREACHABLE, "$error\nCached accounts: $counts")
                            error != null ->
                                SourceCheckResult(SourceCheckStatus.DEGRADED, "$error\nUsing cached accounts: $counts")
                            ok ->
                                SourceCheckResult(
                                    SourceCheckStatus.READY,
                                    "ArchiveTune pool feed $poolDisplay answered and decrypted. Accounts: $counts".trim(),
                                )
                            else ->
                                SourceCheckResult(
                                    SourceCheckStatus.DEGRADED,
                                    "ArchiveTune pool feed answered but returned no accounts yet. Accounts: $counts",
                                )
                        }
                    }
                }
            }
        _poolResult.value = result
        return result
    }

    private suspend fun checkTidal(context: Context): SourceCheckResult {
        PoolAccountManager.refresh(context, force = false)
        val accounts = PoolAccountManager.tidalAccounts()
        if (accounts.isEmpty()) {
            val healthyInstances = runCatching { TidalInstanceHealthManager.healthyUrls(context).size }.getOrDefault(0)
            return if (healthyInstances > 0) {
                SourceCheckResult(
                    status = SourceCheckStatus.DEGRADED,
                    summary = "No Tidal accounts in the source pool, but $healthyInstances public " +
                        "instance(s) are reachable — playback works at reduced quality (may serve previews). " +
                        "For lossless, sign in with your own Tidal account below.",
                )
            } else {
                SourceCheckResult(
                    status = SourceCheckStatus.NOT_CONFIGURED,
                    summary = "No Tidal accounts in the source pool and no public instance is reachable. " +
                        "Sign in with your own Tidal account below, or refresh the pool to pull fresh accounts.",
                )
            }
        }
        val premium = accounts.count { it.premium }

        val probeAccount = accounts.firstOrNull { it.premium } ?: accounts.first()
        val session = runCatching { TidalAccountManager.buildSessionFromBearer(probeAccount.token) }.getOrNull()
        val subscription =
            session?.userId?.let { userId ->
                runCatching { TidalAccountManager.fetchSubscription(probeAccount.token, userId) }.getOrNull()
            }
        val accountLabel =
            when {
                session == null -> "token rejected by the Tidal API (expired — refresh the pool)"
                subscription == TidalAccountManager.Subscription.PREMIUM -> "valid (premium — lossless available)"
                subscription == TidalAccountManager.Subscription.FREE -> "valid but FREE (previews only, no lossless)"
                else -> "valid, subscription tier unknown"
            }
        val accountPathReady = session != null && subscription != TidalAccountManager.Subscription.FREE

        val healthyInstances = runCatching { TidalInstanceHealthManager.healthyUrls(context).size }.getOrDefault(0)

        val summary =
            buildString {
                append("Pool accounts: ${accounts.size} ($premium premium)\n")
                append("Account stream path: $accountLabel\n")
                append("Public instances (optional fallback): $healthyInstances healthy")
                if (accountPathReady) {
                    append("\n\nTidal source is READY via the account path.")
                    if (healthyInstances == 0) {
                        append(
                            " No public instance is reachable, but none is needed — " +
                                "the pool's subscriber token streams directly from Tidal.",
                        )
                    }
                } else {
                    append("\n\nTidal source is ")
                    append(
                        if (healthyInstances > 0) {
                            "PARTIALLY ready: the account path failed, so playback will fall back to a public " +
                                "instance (lower quality, may serve previews)."
                        } else {
                            "NOT ready: the account path failed and no public instance is reachable. " +
                                "Refresh the pool to pull fresh tokens, or add a private Tidal instance."
                        },
                    )
                }
            }
        return SourceCheckResult(
            status =
                when {
                    accountPathReady -> SourceCheckStatus.READY
                    healthyInstances > 0 -> SourceCheckStatus.DEGRADED
                    else -> SourceCheckStatus.UNREACHABLE
                },
            summary = summary,
        )
    }

    private suspend fun checkQobuz(context: Context): SourceCheckResult {
        PoolAccountManager.refresh(context, force = false)
        val accounts = PoolAccountManager.qobuzAccounts()
        if (accounts.isEmpty()) {
            return SourceCheckResult(
                status = SourceCheckStatus.NOT_CONFIGURED,
                summary = "No Qobuz accounts in the source pool. Sign in with your own Qobuz account " +
                    "(token + app_id + app_secret) below, or refresh the pool to pull fresh accounts.",
            )
        }
        val premium = accounts.count { it.premium }

        val first = accounts.first()
        val token =
            QobuzToken(
                token = first.token,
                appId = first.appId,
                appSecret = first.appSecret,
                label = "Source Pool",
                subscription = if (first.premium) "premium" else "",
            )
        val health = QobuzAudioProvider.verifyToken(token, probeTrackId = null, formatId = 5)
        return when (health) {
            TidalAudioProvider.InstanceHealth.HEALTHY ->
                SourceCheckResult(
                    status = SourceCheckStatus.READY,
                    summary = "Pool accounts: ${accounts.size} ($premium premium)\n" +
                        "First token probe: healthy (premium)\n" +
                        "Qobuz source is READY.",
                )

            TidalAudioProvider.InstanceHealth.PREVIEW_ONLY ->
                SourceCheckResult(
                    status = SourceCheckStatus.DEGRADED,
                    summary = "Pool accounts: ${accounts.size} ($premium premium)\n" +
                        "First token probe: preview-only (no subscription)\n" +
                        "The token works, but without a subscription only 30-second previews will play.",
                )

            else ->
                SourceCheckResult(
                    status = SourceCheckStatus.UNREACHABLE,
                    summary = "Pool accounts: ${accounts.size} ($premium premium)\n" +
                        "First token probe: unreachable (token invalid / app_secret mismatch)\n" +
                        "Qobuz source is NOT ready — refresh the pool to pull fresh tokens, " +
                        "or add your own token below.",
                )
        }
    }

    private suspend fun checkAppleMusic(context: Context): SourceCheckResult {
        // A working pool account says nothing about the user's own sign-in.
        val mediaToken = context.dataStore.data.first()[AppleMusicMediaUserTokenKey]?.takeIf { it.isNotBlank() }
            ?: return SourceCheckResult(SourceCheckStatus.NOT_CONFIGURED, "Sign in to check your Apple Music account.")
        val devToken = AppleMusicAudioProvider.devToken()
            ?: return SourceCheckResult(SourceCheckStatus.NOT_CONFIGURED, "Sign in again to refresh Apple Music.")
        val check = AppleMusicAudioProvider.checkStorefront(mediaToken, devToken)
        return when {
            check.id != null -> SourceCheckResult(
                SourceCheckStatus.READY, "Apple Music verified · ${check.id.uppercase()} storefront",
            )
            check.rejected -> SourceCheckResult(
                SourceCheckStatus.DEGRADED, "Apple Music rejected this session. Sign in again.",
            )
            else -> SourceCheckResult(
                SourceCheckStatus.UNREACHABLE, "Could not reach Apple Music. Try again later.",
            )
        }
    }

    private suspend fun checkDeezer(context: Context): SourceCheckResult {
        // Not forced: a throttled pool refresh (the 6h worker keeps it warm) already answers
        // "are credentials available", and a forced refresh on every tap hammered the pool host.
        PoolAccountManager.refresh(context, force = false)
        val availability = DeezerAudioProvider.accountAvailability()
        if (availability.total == 0) {
            return SourceCheckResult(
                status = SourceCheckStatus.NOT_CONFIGURED,
                summary = "No Deezer credentials available. Sign in with your own Deezer account below, " +
                    "or refresh the pool to pick up shared accounts.",
            )
        }
        val origin =
            buildList {
                if (availability.manual) {
                    add("your own account${if (availability.manualPremium) " (premium)" else ""}")
                }
                if (availability.pooled > 0) {
                    add("${availability.pooled} pool account(s), ${availability.pooledPremium} premium")
                }
            }.joinToString(" + ")
        val info = DeezerAudioProvider.verifyPreferredAccount()
        return if (info == null) {
            SourceCheckResult(
                status = SourceCheckStatus.UNREACHABLE,
                summary = "Found $origin, but the Deezer gateway rejected the credential it would use " +
                    "first. Sign in again below, or refresh the pool to pull fresh accounts.",
            )
        } else {
            val tier = if (info.lossless) "lossless (FLAC) available" else "no lossless — 320kbps MP3 at best"
            SourceCheckResult(
                status = SourceCheckStatus.READY,
                summary = "Credentials: $origin. Verified as '${info.name}' — $tier. Deezer source is READY.",
            )
        }
    }

    private suspend fun checkSaavn(): SourceCheckResult {
        val start = System.currentTimeMillis()
        return runCatching {
            val results = com.unshoo.pixelmusic.data.remote.saavn.SaavnService.searchSongs("tum hi ho")
            val latency = System.currentTimeMillis() - start
            if (results.isSuccess && results.getOrNull()?.isNotEmpty() == true) {
                val song = results.getOrNull()!!.first()
                SourceCheckResult(
                    status = SourceCheckStatus.READY,
                    summary = "JioSaavn catalog answered in ${latency} ms · Ready (matched '${song.name}').",
                )
            } else {
                SourceCheckResult(
                    status = SourceCheckStatus.DEGRADED,
                    summary = "JioSaavn answered in ${latency} ms but returned empty results.",
                )
            }
        }.getOrElse { e ->
            SourceCheckResult(
                status = SourceCheckStatus.UNREACHABLE,
                summary = "Failed to connect to JioSaavn API: ${e.message}",
            )
        }
    }

    private suspend fun checkMonochrome(context: Context): SourceCheckResult {
        val custom = LosslessStreamResolver.readSettings(context).monochromeInstances.joinToString("\n")
        var problem = "Could not find the song on the configured servers."
        return try {
            val stream = runInterruptible(Dispatchers.IO) {
                MonochromeInstancePool.resolve(
                    httpClient = LosslessStreamResolver.httpClient,
                    title = "Never Fold",
                    artists = listOf("Sidhu Moose Wala"),
                    album = null,
                    durationMs = null,
                    testing = true,
                    customInstancesRaw = custom,
                    report = { problem = it },
                )
            } ?: return SourceCheckResult(SourceCheckStatus.DEGRADED, problem)

            val recording = listOfNotNull(stream.matchedTitle, stream.matchedArtist).joinToString(" · ")
            val quality = "${stream.label} · ${stream.bitDepth}-bit / ${stream.sampleRate?.div(1000.0)} kHz"
            val decoded = decodeSample(context, stream.uri)
            if (decoded) LosslessStreamResolver.markMonochromeUp()
            val playback = if (decoded) "Decoded 2 seconds on this device." else "Could not decode the audio on this device."
            SourceCheckResult(
                if (decoded) SourceCheckStatus.READY else SourceCheckStatus.DEGRADED,
                "$recording\n$quality\n$playback",
            )
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            SourceCheckResult(SourceCheckStatus.UNREACHABLE, "Could not complete the Monochrome playback check.")
        }
    }

    // Verify real decoding without requesting audio focus or changing the user's queue.
    @androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
    private suspend fun decodeSample(context: Context, url: String): Boolean = withContext(Dispatchers.Main) {
        val player = ExoPlayer.Builder(context.applicationContext).build()
        try {
            val factory = OkHttpDataSource.Factory(LosslessStreamResolver.httpClient)
                .setUserAgent(MonochromeInstancePool.USER_AGENT)
            val item = MediaItem.Builder().setUri(url).setMimeType(MimeTypes.AUDIO_FLAC).build()
            player.volume = 0f
            player.setMediaSource(ProgressiveMediaSource.Factory(factory).createMediaSource(item))
            player.prepare()
            player.play()
            withTimeoutOrNull(18_000L) {
                while (player.currentPosition < 2_000L) {
                    if (player.playerError != null || player.playbackState == androidx.media3.common.Player.STATE_ENDED) {
                        return@withTimeoutOrNull false
                    }
                    delay(100)
                }
                true
            } ?: false
        } finally {
            player.release()
        }
    }
}
