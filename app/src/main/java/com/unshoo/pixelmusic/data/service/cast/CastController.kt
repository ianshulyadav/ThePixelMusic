package com.unshoo.pixelmusic.data.service.cast

import android.content.Context
import android.util.Log
import androidx.mediarouter.media.MediaRouteSelector
import androidx.mediarouter.media.MediaRouter
import com.google.android.gms.cast.Cast
import com.google.android.gms.cast.framework.CastContext
import com.google.android.gms.cast.framework.CastSession
import com.google.android.gms.cast.framework.SessionManagerListener
import com.google.android.gms.common.ConnectionResult
import com.google.android.gms.common.GoogleApiAvailability
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Which receivers are out there, and which one the music is on.
 *
 * The half of casting the screen talks to. Choosing a receiver is the Cast
 * framework's own business — selecting its route starts a session — so this only
 * lists routes, asks for one to be selected, and reports what the session does
 * about it. What *plays* on the receiver is [CastPlayback]'s, which is handed
 * each session as it begins.
 *
 * Nothing here touches the player, and nothing outside the service decides what
 * the receiver plays: the old implementation had the UI, the ViewModel and the
 * service all loading the receiver's queue at the same time, which is why the
 * two halves kept undoing each other.
 *
 * Everything is main-thread, like the router it wraps.
 */
object CastController {
    private const val TAG = "PixelMusicCast"

    data class Device(
        val id: String,
        val name: String,
        val connecting: Boolean,
        val connected: Boolean,
    )

    data class State(
        /** False until the framework is up, and for good where Play Services is missing. */
        val supported: Boolean = false,
        val devices: List<Device> = emptyList(),
        val connectedName: String? = null,
        val connecting: Boolean = false,
    ) {
        val casting: Boolean get() = connectedName != null
    }

    private val _state = MutableStateFlow(State())
    val state: StateFlow<State> = _state.asStateFlow()

    /** The receiver's own volume, 0..1. */
    private val _volume = MutableStateFlow(1f)
    val volume: StateFlow<Float> = _volume.asStateFlow()

    private val _routes = MutableStateFlow<List<MediaRouter.RouteInfo>>(emptyList())
    val routes: StateFlow<List<MediaRouter.RouteInfo>> = _routes.asStateFlow()

    private val _selectedRoute = MutableStateFlow<MediaRouter.RouteInfo?>(null)
    val selectedRoute: StateFlow<MediaRouter.RouteInfo?> = _selectedRoute.asStateFlow()

    private val _isRefreshing = MutableStateFlow(false)
    val isRefreshing: StateFlow<Boolean> = _isRefreshing.asStateFlow()

    private var castContext: CastContext? = null
    private var router: MediaRouter? = null
    private var selector: MediaRouteSelector? = null
    private val started = AtomicBoolean(false)
    private val castInitExecutor by lazy {
        Executors.newSingleThreadExecutor { runnable ->
            Thread(runnable, "cast-init").apply { isDaemon = true }
        }
    }
    private var playback: CastPlayback? = null

    /** The session whose volume is being followed, so it can be let go of. */
    private var watched: CastSession? = null

    /** The session in use, for whoever needs to ask it something (see [CastPlayback]). */
    val currentSession: CastSession? get() = castContext?.sessionManager?.currentCastSession

    private val volumeListener = object : Cast.Listener() {
        override fun onVolumeChanged() {
            watched?.let(::refreshReceiverVolume)
        }
    }

    private val sessionListener = object : SessionManagerListener<CastSession> {
        override fun onSessionStarting(session: CastSession) = update { it.copy(connecting = true) }

        override fun onSessionStarted(session: CastSession, sessionId: String) =
            began(session, resumed = false)

        override fun onSessionStartFailed(session: CastSession, error: Int) {
            Log.w(TAG, "session start failed: $error")
            update { it.copy(connecting = false) }
            playback?.onConnectFailed()
        }

        override fun onSessionEnding(session: CastSession) {
            playback?.onSessionEnding(session)
        }

        override fun onSessionEnded(session: CastSession, error: Int) {
            stopWatching()
            update { it.copy(connecting = false, connectedName = null) }
            playback?.onSessionEnded(error)
            publishDevices()
        }

        override fun onSessionResuming(session: CastSession, sessionId: String) =
            update { it.copy(connecting = true) }

        override fun onSessionResumed(session: CastSession, wasSuspended: Boolean) =
            began(session, resumed = true)

        override fun onSessionResumeFailed(session: CastSession, error: Int) =
            update { it.copy(connecting = false) }

        // A dropped connection the framework is still trying to win back.
        // Nothing to do: the receiver keeps playing its queue meanwhile.
        override fun onSessionSuspended(session: CastSession, reason: Int) = Unit
    }

    /**
     * Brings the framework up, once. Safe to call from anywhere, any number of
     * times; where Google Play Services is absent it settles on unsupported and
     * the Cast row never appears.
     */
    fun ensureStarted(context: Context) {
        if (!started.compareAndSet(false, true)) return
        val app = context.applicationContext
        if (GoogleApiAvailability.getInstance().isGooglePlayServicesAvailable(app) != ConnectionResult.SUCCESS) {
            Log.i(TAG, "Play Services unavailable; casting disabled")
            return
        }
        try {
            // The task form, so the framework's start-up work is not on the main
            // thread of whichever screen happened to ask first.
            CastContext.getSharedInstance(app, castInitExecutor)
                .addOnSuccessListener { ctx -> onReady(app, ctx) }
                .addOnFailureListener { Log.w(TAG, "Cast framework unavailable", it) }
        } catch (e: Exception) {
            Log.w(TAG, "Cast framework unavailable", e)
        }
    }

    private fun onReady(app: Context, ctx: CastContext) {
        castContext = ctx
        router = MediaRouter.getInstance(app)
        selector = ctx.mergedSelector
        ctx.sessionManager.addSessionManagerListener(sessionListener, CastSession::class.java)
        update { it.copy(supported = true) }
        // A session that outlived the process: the framework restores it on its
        // own and reports it through the listener, but one already live by the
        // time this runs would be reported to nobody.
        ctx.sessionManager.currentCastSession?.takeIf { it.isConnected }?.let { began(it, resumed = true) }
    }

    /** Binds the service's playback half; it is handed any session already live. */
    fun attach(target: CastPlayback) {
        playback = target
        castContext?.sessionManager?.currentCastSession
            ?.takeIf { it.isConnected }
            ?.let { target.onSessionBegan(it, resumed = true) }
    }

    fun detach(target: CastPlayback) {
        if (playback === target) playback = null
    }

    /**
     * Keeps [State.devices] current until the returned function is called.
     * [active] asks the router to scan rather than merely listen, which finds a
     * receiver in a couple of seconds instead of a minute — worth it only while
     * somebody is looking at the list.
     */
    fun discover(active: Boolean): () -> Unit {
        val router = router ?: return {}
        val selector = selector ?: return {}
        val callback = object : MediaRouter.Callback() {
            override fun onRouteAdded(router: MediaRouter, route: MediaRouter.RouteInfo) = publishDevices()
            override fun onRouteRemoved(router: MediaRouter, route: MediaRouter.RouteInfo) = publishDevices()
            override fun onRouteChanged(router: MediaRouter, route: MediaRouter.RouteInfo) = publishDevices()

            override fun onRouteSelected(
                router: MediaRouter,
                selected: MediaRouter.RouteInfo,
                reason: Int,
            ) = publishDevices()

            override fun onRouteUnselected(
                router: MediaRouter,
                route: MediaRouter.RouteInfo,
                reason: Int,
            ) = publishDevices()
        }
        val flags = MediaRouter.CALLBACK_FLAG_REQUEST_DISCOVERY or
            if (active) MediaRouter.CALLBACK_FLAG_PERFORM_ACTIVE_SCAN else 0
        router.addCallback(selector, callback, flags)
        publishDevices()
        return { runCatching { router.removeCallback(callback) } }
    }

    fun connect(deviceId: String) {
        val router = router ?: return
        val route = router.routes.firstOrNull { it.id == deviceId } ?: return
        update { it.copy(connecting = true) }
        router.selectRoute(route)
    }

    /**
     * Ends the session. [resumeHere] says the listener asked to bring the music
     * back to this phone, rather than the receiver having gone away — see
     * [CastPlayback.onSessionEnded].
     */
    fun disconnect(resumeHere: Boolean) {
        playback?.resumeHereOnEnd = resumeHere
        castContext?.sessionManager?.endCurrentSession(true)
    }

    fun setVolume(level: Float) {
        if (!level.isFinite()) return
        val session = currentSession ?: return
        val value = level.coerceIn(0f, 1f)
        try {
            session.volume = value.toDouble()
            _volume.value = value
        } catch (e: Exception) {
            Log.w(TAG, "could not set receiver volume", e)
        }
    }

    private fun began(session: CastSession, resumed: Boolean) {
        watch(session)
        update {
            it.copy(
                connecting = false,
                connectedName = session.castDevice?.friendlyName ?: it.connectedName ?: "Cast",
            )
        }
        publishDevices()
        playback?.onSessionBegan(session, resumed)
    }

    private fun watch(session: CastSession) {
        stopWatching()
        watched = session
        runCatching { session.addCastListener(volumeListener) }
        refreshReceiverVolume(session)
    }

    private fun refreshReceiverVolume(session: CastSession) {
        // A connecting receiver may not have reported a finite volume yet.
        val level = session.volume.toFloat()
        if (level.isFinite()) _volume.value = level.coerceIn(0f, 1f)
    }

    private fun stopWatching() {
        watched?.let { runCatching { it.removeCastListener(volumeListener) } }
        watched = null
    }

    private fun publishDevices() {
        val router = router
        val selector = selector
        val matchingRoutes = if (router == null || selector == null) {
            emptyList()
        } else {
            router.routes.filter { !it.isDefault && it.isEnabled && it.matchesSelector(selector) }
        }
        _routes.value = matchingRoutes
        _selectedRoute.value = router?.selectedRoute?.takeIf { matchingRoutes.any { m -> m.id == it.id } }

        val devices = matchingRoutes
            .map {
                Device(
                    id = it.id,
                    name = it.name,
                    connecting = it.connectionState == MediaRouter.RouteInfo.CONNECTION_STATE_CONNECTING,
                    connected = it.isSelected,
                )
            }
            .sortedBy { it.name.lowercase() }
        update { it.copy(devices = devices) }
    }

    private inline fun update(change: (State) -> State) {
        val next = change(_state.value)
        _state.value = next
        CastMirror.publishConnecting(next.connecting)
    }
}
