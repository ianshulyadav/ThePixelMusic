/*
 * Ported from ArchiveTune (2026) — © Rukamori, GPL-3.0 (ui/screens/settings/SourceCheckService.kt).
 *
 * Health probes behind the "Check source" buttons in Settings → Lossless Sources. The Qobuz-backup,
 * Amazon, JioSaavn and YouTube probes were not ported (no resolver for the first two in this app;
 * JioSaavn/YouTube have their own paths in PixelMusic). A Source Pool feed probe was added.
 */

package com.unshoo.pixelmusic.data.lossless

import android.content.Context
import android.os.SystemClock
import androidx.media3.common.Player
import androidx.media3.exoplayer.DefaultLoadControl
import com.unshoo.pixelmusic.data.service.player.PlaybackBuffer
import com.unshoo.pixelmusic.R
import com.unshoo.pixelmusic.data.lossless.cache.LosslessCachingDataSource
import com.unshoo.pixelmusic.utils.formatDuration
import androidx.media3.common.MediaItem
import androidx.media3.common.C
import androidx.media3.datasource.DefaultDataSource
import com.unshoo.pixelmusic.data.addons.AddonStreamRegistry
import com.unshoo.pixelmusic.data.addons.MonochromeSessions
import com.unshoo.pixelmusic.data.feed.ArtistHelper
import com.unshoo.pixelmusic.data.lossless.applemusic.AppleMusicDrm
import com.unshoo.pixelmusic.data.lossless.audiosource.DirectStream
import com.unshoo.pixelmusic.data.lossless.playback.LosslessSchemeRoutingDataSource
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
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
                    AudioSourceType.LOCAL ->
                        SourceCheckResult(
                            status = SourceCheckStatus.READY,
                            summary = "On-device library files play directly without streaming.",
                        )
                    AudioSourceType.TELEGRAM ->
                        SourceCheckResult(
                            status = SourceCheckStatus.READY,
                            summary = "Managed via Telegram Connections.",
                        )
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
        // Verification and playback must use the same expiry and refresh policy.
        val userToken = LosslessStreamResolver.ensureValidTidalToken(context).orEmpty()
        if (userToken.isNotEmpty()) {
            val session = runCatching { TidalAccountManager.buildSessionFromBearer(userToken) }.getOrNull()
            val subscription = session?.userId?.let { userId ->
                runCatching { TidalAccountManager.fetchSubscription(userToken, userId) }.getOrNull()
            }
            if (session != null && subscription == TidalAccountManager.Subscription.PREMIUM) {
                return SourceCheckResult(
                    status = SourceCheckStatus.READY,
                    summary = "Your Tidal account has a premium subscription.",
                )
            }
            if (session != null) {
                return SourceCheckResult(
                    status = SourceCheckStatus.DEGRADED,
                    summary = if (subscription == TidalAccountManager.Subscription.FREE) {
                        "Signed in to Tidal, but the account only supports previews."
                    } else {
                        "Signed in to Tidal, but the subscription could not be verified."
                    },
                )
            }
        }
        PoolAccountManager.refresh(context, force = false)
        val accounts = PoolAccountManager.tidalAccounts()
        if (accounts.isEmpty()) {
            val healthyInstances = runCatching { TidalInstanceHealthManager.healthyUrls(context).size }.getOrDefault(0)
            return if (healthyInstances > 0) {
                SourceCheckResult(
                    status = SourceCheckStatus.DEGRADED,
                    summary = "$healthyInstances Tidal instance(s) reachable. Quality may be limited to previews.",
                )
            } else {
                SourceCheckResult(
                    status = SourceCheckStatus.NOT_CONFIGURED,
                    summary = "No Tidal source is available. Check instances or refresh the pool.",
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
        val accountPathReady = session != null && subscription == TidalAccountManager.Subscription.PREMIUM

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
        val prefs = context.dataStore.data.first()
        val userTokens = QobuzToken.listFromJson(prefs[com.unshoo.pixelmusic.data.lossless.constants.QobuzTokensKey])
        var previewOnly = false
        // Web login appends the newest account. An expired older login must not mask it.
        for (token in userTokens.asReversed()) {
            val health = QobuzAudioProvider.verifyToken(token, probeTrackId = null, formatId = 5)
            when (health) {
                TidalAudioProvider.InstanceHealth.HEALTHY -> return SourceCheckResult(
                    status = SourceCheckStatus.READY,
                    summary = "Your Qobuz token is active (lossless available).",
                )
                TidalAudioProvider.InstanceHealth.PREVIEW_ONLY -> previewOnly = true
                else -> Unit
            }
        }
        if (previewOnly) {
            return SourceCheckResult(SourceCheckStatus.DEGRADED, "Qobuz only confirmed preview access.")
        }
        PoolAccountManager.refresh(context, force = false)
        val accounts = PoolAccountManager.qobuzAccounts()
        if (accounts.isEmpty()) {
            return SourceCheckResult(
                status = SourceCheckStatus.NOT_CONFIGURED,
                summary = "No Qobuz source is available. Check instances or refresh the pool.",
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
                summary = "No Deezer source is available. Check the configured pool.",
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
                    "first. Check the configured pool.",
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
        val result = testSong(context, AudioSourceType.MONOCHROME, "Never Fold", "Sidhu Moose Wala")
        val playback = result.error ?: result.detail
        return SourceCheckResult(
            if (result.played) SourceCheckStatus.READY else SourceCheckStatus.DEGRADED,
            listOfNotNull(result.recording, result.quality, playback).joinToString("\n"),
        )
    }

    data class SongTest(
        val recording: String? = null,
        val quality: String? = null,
        val played: Boolean = false,
        val detail: String? = null,
        val error: String? = null,
    )

    // Use a unique ID for test licenses. Never change a song override, the queue or a playback URL.
    suspend fun testSong(
        context: Context,
        source: AudioSourceType,
        title: String,
        artist: String,
        album: String? = null,
        durationMs: Long? = null,
        onStream: (SongTest) -> Unit = {},
    ): SongTest {
        val id = "test-" + java.util.UUID.randomUUID()
        val request = LosslessStreamResolver.Request(id, title, ArtistHelper.splitArtists(artist), album, durationMs)
        var progress = SongTest()
        var problem = "No matching recording on the configured servers."
        return try {
            val stream = withTimeoutOrNull(if (source == AudioSourceType.APPLE) 30_000L else 75_000L) {
                withContext(Dispatchers.IO) {
                    val settings = LosslessStreamResolver.readSettings(context)
                    when (source) {
                        AudioSourceType.MONOCHROME -> runInterruptible {
                            MonochromeInstancePool.resolve(
                                httpClient = LosslessStreamResolver.httpClient,
                                title = title,
                                artists = request.artists,
                                album = album,
                                durationMs = durationMs,
                                testing = true,
                                customInstancesRaw = settings.monochromeInstances.joinToString("\n"),
                                report = { problem = it },
                            )
                        }
                        AudioSourceType.APPLE -> {
                            if (AppleMusicAudioProvider.mediaUserToken() == null) {
                                problem = "Sign in to Apple Music to test a song."
                                return@withContext null
                            }
                            problem = "Couldn’t open this song. Check your subscription or try another recording."
                            LosslessStreamResolver.resolveAppleStream(context, request, settings, strictMatch = false)
                        }
                        else -> error("Unsupported module")
                    }
                }
            } ?: return progress.copy(error = problem)
            progress = SongTest(
                recording = listOfNotNull(stream.matchedTitle ?: title, stream.matchedArtist ?: artist)
                    .filter { it.isNotBlank() }.joinToString(" · "),
                quality = stream.testQuality(),
            )
            onStream(progress)
            val result = checkPlayback(context, id, stream, durationMs, progress, onStream)
            if (result.played && source == AudioSourceType.MONOCHROME) LosslessStreamResolver.markMonochromeUp()
            result
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            progress.copy(error = "Couldn’t complete the playback check. Try again.")
        } finally {
            if (source == AudioSourceType.APPLE) AppleMusicDrm.clear(id)
        }
    }

    internal fun DirectStream.testQuality(): String {
        if (source == AudioSourceType.APPLE) {
            val rate = label.takeLastWhile { it.isDigit() }
            val codec = if (codecs == "mp4a.40.5") "HE-AAC" else "AAC"
            return if (rate.isBlank()) codec else "$codec · $rate kbps"
        }
        return listOfNotNull(
            if ((bitDepth ?: 0) >= 24 || (sampleRate ?: 0) > 48_000) "Hi-Res FLAC" else "FLAC",
            bitDepth?.let { "$it-bit" },
            sampleRate?.let { "${it / 1000.0} kHz" },
        ).joinToString(" · ")
    }

    // Verify real decoding without requesting audio focus or changing the user's queue.
    @androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
    private suspend fun checkPlayback(
        context: Context, id: String, stream: DirectStream, durationMs: Long?,
        progress: SongTest, onStream: (SongTest) -> Unit,
    ): SongTest = withContext(Dispatchers.Main) {
        val apple = stream.source == AudioSourceType.APPLE
        val player = ExoPlayer.Builder(context.applicationContext).apply {
            if (!apple) {
                val window = MonochromeProbe.WINDOW_MS.toInt()
                setLoadControl(DefaultLoadControl.Builder()
                    .setBufferDurationsMs(window, window + 2_000, PlaybackBuffer.MONOCHROME_START_MS, 2_000)
                    .setPrioritizeTimeOverSizeThresholds(true)
                    .build())
            }
        }.build()
        try {
            val client = LosslessStreamResolver.httpClient
            val http = OkHttpDataSource.Factory(
                if (apple) client else client.newBuilder()
                    .addInterceptor(MonochromeSessions.shared.interceptor(testing = true)).build()
            )
            if (!apple) http.setUserAgent(MonochromeInstancePool.USER_AGENT)
            val router = LosslessSchemeRoutingDataSource.create(DefaultDataSource.Factory(context, http), http, client)
            val dataSource = if (apple) router else LosslessCachingDataSource.Factory(
                context, router, readAheadLimit = { 512 * 1024L }, diagnostic = true,
            )
            val factory = DefaultMediaSourceFactory(context).setDataSourceFactory(dataSource)
            val item = MediaItem.Builder().setMediaId(id).setUri(stream.uri)
                .setMimeType(AddonStreamRegistry.containerMimeOf(stream.uri) ?: stream.mimeType)
            if (apple) {
                factory.setDrmSessionManagerProvider(AppleMusicDrm.drmSessionManagerProvider)
                item.setDrmConfiguration(MediaItem.DrmConfiguration.Builder(C.WIDEVINE_UUID).setMultiSession(true).build())
            }
            player.volume = 0f
            player.setMediaSource(factory.createMediaSource(item.build()))
            player.prepare()
            if (!apple) {
                return@withContext checkMonochromeWindow(
                    context, player, stream.matchedDurationMs ?: durationMs, progress, onStream,
                )
            }
            player.play()
            val decoded = withTimeoutOrNull(18_000L) {
                while (player.currentPosition < 2_000L) {
                    if (player.playerError != null || player.playbackState == androidx.media3.common.Player.STATE_ENDED) {
                        return@withTimeoutOrNull false
                    }
                    delay(100)
                }
                true
            } ?: false
            progress.copy(played = decoded, error = if (decoded) null else "Couldn’t decode two seconds on this device.")
        } finally {
            player.release()
        }
    }

    private suspend fun checkMonochromeWindow(
        context: Context, player: Player, expectedMs: Long?,
        progress: SongTest, onStream: (SongTest) -> Unit,
    ): SongTest {
        val startedAt = SystemClock.elapsedRealtime()
        var playingAt: Long? = null
        var peakAhead = 0L
        var lastDetail: String? = null
        while (true) {
            val now = SystemClock.elapsedRealtime()
            val position = player.currentPosition
            val buffered = player.bufferedPosition
            val state = player.playbackState
            val ahead = (buffered - position).coerceAtLeast(0L)
            peakAhead = maxOf(peakAhead, ahead)
            if (player.playerError != null) return progress.copy(error = context.getString(R.string.module_probe_error))
            val reading = MonochromeProbe.evaluate(
                expectedMs, player.duration, buffered, position, playingAt != null,
                ended = state == Player.STATE_ENDED, buffering = state != Player.STATE_READY,
            )
            val target = formatDuration(reading.targetMs)
            val duration = reading.durationMs?.let(::formatDuration)
            val detail = when (reading.stage) {
                MonochromeProbe.Stage.WRONG_DURATION -> return progress.copy(
                    error = context.getString(R.string.module_probe_mismatch, duration, formatDuration(requireNotNull(expectedMs))),
                )
                MonochromeProbe.Stage.TRUNCATED -> return progress.copy(error = context.getString(R.string.module_probe_short))
                MonochromeProbe.Stage.STALLED -> return progress.copy(
                    error = context.getString(R.string.module_probe_stall, formatDuration(position)),
                )
                MonochromeProbe.Stage.PASSED -> return progress.copy(
                    played = true,
                    detail = context.getString(R.string.module_probe_passed, target, formatDuration(peakAhead)) +
                        (duration?.let { context.getString(R.string.module_probe_duration, it) }.orEmpty()),
                )
                MonochromeProbe.Stage.PREFETCH -> context.getString(
                    R.string.module_probe_fetch, formatDuration(buffered.coerceAtLeast(0L)),
                )
                MonochromeProbe.Stage.PLAY -> {
                    if (playingAt == null) {
                        playingAt = now
                        player.play()
                    }
                    context.getString(R.string.module_probe_play, formatDuration(position), target, formatDuration(ahead))
                }
            }
            val deadline = playingAt?.let { it + reading.targetMs + 5_000L } ?: (startedAt + 15_000L)
            if (now > deadline) return progress.copy(error = context.getString(R.string.module_probe_timeout, detail))
            if (detail != lastDetail) {
                lastDetail = detail
                onStream(progress.copy(detail = detail))
            }
            delay(150L)
        }
    }
}
