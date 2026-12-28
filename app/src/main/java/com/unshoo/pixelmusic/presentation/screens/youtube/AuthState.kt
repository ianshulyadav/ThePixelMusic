package com.unshoo.pixelmusic.presentation.screens.youtube

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import unshoo.ianshulyadav.pixelmusic.innertube.PlaybackAuthState
import unshoo.ianshulyadav.pixelmusic.innertube.models.AccountInfo
import unshoo.ianshulyadav.pixelmusic.innertube.models.response.YouTubeChannel

internal sealed interface LoginStep {
    data class PickChannel(val channels: List<YouTubeChannel>, val current: Int?) : LoginStep
    data object Browser : LoginStep
    data object Checking : LoginStep
    data object VerificationFailed : LoginStep
    data class Confirm(val profile: AccountInfo, val saveFailed: Boolean = false) : LoginStep
    data object Saving : LoginStep
    data object Connected : LoginStep
}

internal class YouTubeLogin(
    private val scope: CoroutineScope,
    private val fetch: suspend (PlaybackAuthState) -> AccountInfo?,
    private val persist: suspend (PlaybackAuthState, AccountInfo) -> Unit,
    private val activate: (PlaybackAuthState, AccountInfo) -> Unit,
    private val discover: suspend (PlaybackAuthState) -> List<YouTubeChannel> = { emptyList() },
) {
    private val step = MutableStateFlow<LoginStep>(LoginStep.Browser)
    internal val login = step.asStateFlow()

    // Never put a pending browser session in Compose state, saved state or the shared player.
    private var candidate: PlaybackAuthState? = null

    private var picker: LoginStep.PickChannel? = null
    private var original: PlaybackAuthState? = null
    private var expected: YouTubeChannel? = null
    private var switching = false

    fun verify(session: PlaybackAuthState, manual: Boolean, switchCurrent: Boolean = false) {
        if (step.value != LoginStep.Browser) return
        if (!session.hasLoginCookie) {
            if (manual) step.value = LoginStep.VerificationFailed
            return
        }
        switching = switchCurrent
        original = session
        candidate = session
        checkProfile()
    }

    fun chooseChannel(index: Int) {
        val options = step.value as? LoginStep.PickChannel ?: return
        val channel = options.channels.getOrNull(index) ?: return
        val login = original ?: return
        expected = channel
        candidate = channel.sessionFor(login)
        checkProfile()
    }

    fun backToChannels(): Boolean {
        val options = picker ?: return false
        if (step.value !is LoginStep.Confirm && step.value != LoginStep.VerificationFailed) return false
        candidate = original
        expected = null
        step.value = options
        return true
    }

    internal fun checkProfile() {
        if (step.value != LoginStep.Browser && step.value != LoginStep.VerificationFailed &&
            step.value !is LoginStep.PickChannel) return
        val login = candidate ?: return returnToBrowser()
        step.value = LoginStep.Checking
        scope.launch {
            if (expected == null) {
                val channels = withTimeoutOrNull(8_000L) { discover(login) }.orEmpty()
                if (candidate !== login) return@launch
                if (switching && channels.isEmpty()) {
                    step.value = LoginStep.VerificationFailed
                    return@launch
                }
                if (channels.size > 1 || switching || channels.singleOrNull()?.pageId != null) {
                    val current = channels.indexOfFirst { it.pageId == login.pageId }.takeIf { switching && it >= 0 }
                    val options = LoginStep.PickChannel(channels, current)
                    picker = options
                    step.value = options
                    return@launch
                }
                channels.singleOrNull()?.let {
                    expected = it
                    candidate = it.sessionFor(login)
                }
            }
            val session = candidate ?: return@launch
            val info = withTimeoutOrNull(15_000L) { fetch(session) }
            if (candidate !== session) return@launch
            step.value = if (info == null || expected?.matches(info) == false) {
                LoginStep.VerificationFailed
            } else LoginStep.Confirm(info)
        }
    }

    internal fun returnToBrowser() {
        if (step.value == LoginStep.Saving || step.value == LoginStep.Connected) return
        candidate = null
        original = null
        expected = null
        picker = null
        step.value = LoginStep.Browser
    }

    internal fun connect() {
        val confirmation = step.value as? LoginStep.Confirm ?: return
        val session = candidate ?: return
        step.value = LoginStep.Saving
        scope.launch {
            val profile = confirmation.profile
            try {
                persist(session, profile)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                step.value = confirmation.copy(saveFailed = true)
                return@launch
            }
            candidate = null
            original = null
            activate(session, profile)
            step.value = LoginStep.Connected
        }
    }
}

// null means wait. An empty ID asks the account API to resolve the signed-in channel
// from the cookie when the page still has stale signed-out configuration.
internal fun loginChannelId(ready: Boolean, channelId: String, allowAccountLookup: Boolean): String? =
    when {
        ready && channelId.isNotBlank() -> channelId
        allowAccountLookup -> ""
        else -> null
    }

// A Google redirect can finish before either the YouTube cookies or the page config is ready.
// Keep watching until verification starts or the sign-in screen leaves the foreground.
internal suspend fun watchMusicSignIn(
    isMusicPage: () -> Boolean,
    probe: (allowAccountLookup: Boolean) -> Unit,
) {
    var attempts = 0
    while (true) {
        if (isMusicPage()) {
            probe(attempts >= 6)
            attempts++
        } else {
            attempts = 0
        }
        delay(if (attempts > 6) 1500L else 500L)
    }
}

// Google may use a country domain while transferring the signed-in session to YouTube.
internal fun isLoginHost(host: String): Boolean =
    listOf("google.com", "google.co.in", "youtube.com", "youtube.co.in").any {
        host.equals(it, ignoreCase = true) || host.endsWith(".$it", ignoreCase = true)
    }

// Only use this fallback with a cleared, dedicated login profile. A shared browser
// could still contain another account's session before Google verification finishes.
internal suspend fun watchFreshYouTubeSession(
    sessionReady: () -> Boolean,
    onStalledRedirect: () -> Unit,
) {
    var consecutive = 0
    while (true) {
        delay(1000)
        consecutive = if (sessionReady()) consecutive + 1 else 0
        if (consecutive >= 5) {
            onStalledRedirect()
            return
        }
    }
}
