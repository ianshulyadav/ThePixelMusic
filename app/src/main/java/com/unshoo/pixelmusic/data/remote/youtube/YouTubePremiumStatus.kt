package com.unshoo.pixelmusic.data.remote.youtube

import unshoo.ianshulyadav.pixelmusic.innertube.PlaybackAuthState
import unshoo.ianshulyadav.pixelmusic.innertube.utils.parseCookieString
import unshoo.ianshulyadav.pixelmusic.innertube.utils.sha1
import java.util.concurrent.TimeUnit

/**
 * Tracks whether the signed-in YouTube Music account has an active Premium entitlement so
 * playback does not re-probe Premium endpoints on every song for free or expired accounts.
 *
 * - Populated once at account login / account switch / stale cold-start via `account/account_menu`.
 * - Automatically demotes to [State.INACTIVE] after [EXPIRE_CONSECUTIVE_THRESHOLD] consecutive
 *   valid authenticated Music responses that return only standard (non-774/141) formats.
 * - Re-verified automatically on re-login, account switch, or after [RECHECK_TTL_MS].
 */
internal object YouTubePremiumStatus {

    enum class State {
        UNKNOWN,
        ACTIVE,
        INACTIVE,
    }

    internal const val EXPIRE_CONSECUTIVE_THRESHOLD = 2
    internal val RECHECK_TTL_MS = TimeUnit.DAYS.toMillis(7)

    private val lock = Any()
    @Volatile private var cachedAccountKey: String? = null
    @Volatile private var cachedState: State = State.UNKNOWN
    @Volatile private var cachedCheckedAtMs: Long = 0L
    @Volatile private var consecutiveStandardCount: Int = 0
    @Volatile private var persistenceListener: ((accountKey: String, state: State, checkedAtMs: Long) -> Unit)? = null

    fun setPersistenceListener(listener: ((accountKey: String, state: State, checkedAtMs: Long) -> Unit)?) {
        persistenceListener = listener
    }

    /** Stable account identifier that survives visitorData and unrelated cookie rotations. */
    fun accountKey(auth: PlaybackAuthState): String? {
        if (!auth.hasLoginCookie) return null
        val syncId = auth.dataSyncId?.takeIf { it.isNotBlank() }
        if (syncId != null) return "id:$syncId"
        val map = parseCookieString(auth.cookie.orEmpty())
        val token = map["SAPISID"]?.takeIf { it.isNotBlank() }
            ?: map["__Secure-3PAPISID"]?.takeIf { it.isNotBlank() }
            ?: map["__Secure-1PAPISID"]?.takeIf { it.isNotBlank() }
            ?: auth.cookie.orEmpty()
        return "ck:${sha1(token)}"
    }

    fun hydrate(accountKey: String?, state: State, checkedAtMs: Long) {
        synchronized(lock) {
            cachedAccountKey = accountKey?.takeIf { it.isNotBlank() }
            cachedState = if (cachedAccountKey == null) State.UNKNOWN else state
            cachedCheckedAtMs = if (cachedAccountKey == null) 0L else checkedAtMs
            consecutiveStandardCount = 0
        }
    }

    fun currentState(auth: PlaybackAuthState): State {
        val key = accountKey(auth) ?: return State.INACTIVE
        return synchronized(lock) {
            if (cachedAccountKey == key) cachedState else State.UNKNOWN
        }
    }

    /**
     * Returns true when playback is allowed to try YouTube Music Premium formats (774 / 141).
     * Confirmed free or expired accounts ([State.INACTIVE]) skip Premium probing immediately.
     */
    fun shouldUsePremium(auth: PlaybackAuthState): Boolean {
        if (!auth.hasLoginCookie) return false
        return currentState(auth) != State.INACTIVE
    }

    /** True only when the account has never been checked or the cached login check is stale. */
    fun needsLoginCheck(auth: PlaybackAuthState, nowMs: Long = System.currentTimeMillis()): Boolean {
        val key = accountKey(auth) ?: return false
        return synchronized(lock) {
            cachedAccountKey != key ||
                cachedState == State.UNKNOWN ||
                cachedCheckedAtMs <= 0L ||
                (nowMs - cachedCheckedAtMs) >= RECHECK_TTL_MS
        }
    }

    /** Records an authoritative result from the login-time account menu check. */
    fun recordChecked(auth: PlaybackAuthState, isPremium: Boolean, nowMs: Long = System.currentTimeMillis()) {
        val key = accountKey(auth) ?: return
        val next = if (isPremium) State.ACTIVE else State.INACTIVE
        val notify = synchronized(lock) {
            val changed = cachedAccountKey != key || cachedState != next || (nowMs - cachedCheckedAtMs) >= TimeUnit.HOURS.toMillis(1)
            cachedAccountKey = key
            cachedState = next
            cachedCheckedAtMs = nowMs
            consecutiveStandardCount = 0
            changed
        }
        if (notify) {
            persistenceListener?.invoke(key, next, nowMs)
        }
    }

    /**
     * Updates cached entitlement from a valid authenticated Music player response.
     * Network errors / timeouts must NOT call this method.
     */
    fun recordPlaybackResult(
        auth: PlaybackAuthState,
        itag: Int?,
        fromAuthenticatedMusic: Boolean,
        nowMs: Long = System.currentTimeMillis(),
    ): State {
        val key = accountKey(auth) ?: return State.INACTIVE
        if (!fromAuthenticatedMusic) return currentState(auth)

        val isPremiumFormat = YouTubePlaybackPolicy.isPremiumItag(itag)
        var changedTo: State? = null
        val resultingState = synchronized(lock) {
            if (cachedAccountKey != key) {
                cachedAccountKey = key
                cachedState = State.UNKNOWN
                cachedCheckedAtMs = 0L
                consecutiveStandardCount = 0
            }
            if (isPremiumFormat) {
                consecutiveStandardCount = 0
                if (cachedState != State.ACTIVE) {
                    cachedState = State.ACTIVE
                    cachedCheckedAtMs = nowMs
                    changedTo = State.ACTIVE
                }
            } else if (itag != null) {
                consecutiveStandardCount += 1
                if (cachedState != State.INACTIVE && consecutiveStandardCount >= EXPIRE_CONSECUTIVE_THRESHOLD) {
                    cachedState = State.INACTIVE
                    cachedCheckedAtMs = nowMs
                    consecutiveStandardCount = 0
                    changedTo = State.INACTIVE
                }
            }
            cachedState
        }
        changedTo?.let { next ->
            persistenceListener?.invoke(key, next, nowMs)
            PixelMusicHelper.printd(
                if (next == State.INACTIVE) {
                    "YouTube Music Premium appears expired/inactive; skipping Premium probing until next login check."
                } else {
                    "YouTube Music Premium confirmed active via itag=$itag."
                }
            )
        }
        return resultingState
    }

    fun clear() {
        synchronized(lock) {
            cachedAccountKey = null
            cachedState = State.UNKNOWN
            cachedCheckedAtMs = 0L
            consecutiveStandardCount = 0
        }
    }
}
