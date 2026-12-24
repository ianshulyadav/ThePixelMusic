package com.unshoo.pixelmusic.data.remote.youtube.playback

import okhttp3.ConnectionPool
import okhttp3.Dns
import okhttp3.Interceptor
import java.lang.ref.WeakReference
import java.net.ConnectException
import java.net.Inet4Address
import java.net.InetAddress
import java.net.NoRouteToHostException
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArrayList

/**
 * Keeps YouTube API (`youtubei`, `music.youtube.com`) and media (`*.googlevideo.com`) requests
 * on the same IP address family per network.
 *
 * Dual-stack connections can send the `/player` call over IPv6 and the resulting media fetch over
 * IPv4 (or vice versa), causing googlevideo to return HTTP 403 for every client. On a 403 refusal,
 * [beginTrial] temporarily pins YouTube hosts to IPv4 for the current network and retries once;
 * [endTrial] persists the pin only if that retry succeeds, otherwise backs off for 30 minutes.
 */
internal object YouTubeAddressFamily {

    interface Store {
        fun read(): String?
        fun write(value: String)
    }

    const val UNKNOWN_NETWORK = "unknown"
    private const val TRIAL_COOLDOWN_MS = 30 * 60 * 1000L
    private const val MAX_PERSISTED_NETWORKS = 16

    private val YOUTUBE_DOMAINS = arrayOf(
        "googlevideo.com",
        "youtube.com",
        "youtubei.googleapis.com",
        "youtube-nocookie.com",
    )

    @Volatile var networkKey: () -> String = { UNKNOWN_NETWORK }
    @Volatile var onConnectionsInvalidated: (() -> Unit)? = null
    @Volatile var nowMs: () -> Long = System::currentTimeMillis
    @Volatile private var store: Store? = null

    private val ipv4Pinned = LinkedHashSet<String>()
    private val activeTrials = HashSet<String>()
    private val cooldownUntil = ConcurrentHashMap<String, Long>()
    private val invalidationListeners = CopyOnWriteArrayList<() -> Unit>()
    private val registeredPools = CopyOnWriteArrayList<WeakReference<ConnectionPool>>()

    fun addConnectionInvalidationListener(listener: () -> Unit): () -> Unit {
        invalidationListeners.add(listener)
        return { invalidationListeners.remove(listener) }
    }

    /** Registers an OkHttp [ConnectionPool] via weak reference so replaced clients never leak. */
    fun registerConnectionPool(pool: ConnectionPool) {
        registeredPools.removeIf { ref ->
            val target = ref.get()
            target == null || target === pool
        }
        registeredPools.add(WeakReference(pool))
    }

    private fun invalidateConnections() {
        runCatching { onConnectionsInvalidated?.invoke() }
        invalidationListeners.forEach { listener ->
            runCatching { listener.invoke() }
        }
        registeredPools.removeIf { ref ->
            val pool = ref.get() ?: return@removeIf true
            runCatching { pool.evictAll() }
            false
        }
    }

    fun install(persistence: Store) {
        store = persistence
        val restored = runCatching { persistence.read() }.getOrNull().orEmpty()
            .lineSequence()
            .map(String::trim)
            .filter { it.isNotEmpty() && it != UNKNOWN_NETWORK }
            .toList()
        synchronized(this) {
            ipv4Pinned.addAll(restored)
        }
    }

    fun isYouTubeHost(host: String): Boolean {
        val lower = host.lowercase()
        return YOUTUBE_DOMAINS.any { domain -> lower == domain || lower.endsWith(".$domain") }
    }

    fun isIpv4Only(): Boolean {
        val key = networkKey()
        return synchronized(this) { key in ipv4Pinned }
    }

    fun filterAddresses(host: String, addresses: List<InetAddress>): List<InetAddress> {
        if (!isYouTubeHost(host) || !isIpv4Only()) return addresses
        return addresses.filterIsInstance<Inet4Address>().ifEmpty { addresses }
    }

    fun wrapDns(delegate: Dns): Dns = Dns { host ->
        filterAddresses(host, delegate.lookup(host))
    }

    val connectGuard = Interceptor { chain ->
        try {
            chain.proceed(chain.request())
        } catch (e: ConnectException) {
            releaseIfPinned(chain.request().url.host)
            throw e
        } catch (e: NoRouteToHostException) {
            releaseIfPinned(chain.request().url.host)
            throw e
        }
    }

    /** Starts an IPv4-only trial on the current network if eligible; returns the trial key. */
    fun beginTrial(): String? {
        val key = networkKey()
        val now = nowMs()
        cooldownUntil[key]?.let { until ->
            if (now < until) return null
            cooldownUntil.remove(key, until)
        }
        val started = synchronized(this) {
            if (key in ipv4Pinned) {
                false
            } else {
                ipv4Pinned.add(key)
                activeTrials.add(key)
                true
            }
        }
        if (!started) return null
        invalidateConnections()
        return key
    }

    /** Records the outcome of a trial returned by [beginTrial]. */
    fun endTrial(key: String, succeeded: Boolean) {
        if (succeeded) {
            val serialized = synchronized(this) {
                if (!activeTrials.remove(key)) return
                serializeConfirmedLocked()
            }
            persist(serialized)
        } else {
            val removed = synchronized(this) {
                if (!activeTrials.remove(key)) return@synchronized false
                ipv4Pinned.remove(key)
                true
            }
            if (removed) {
                cooldownUntil[key] = nowMs() + TRIAL_COOLDOWN_MS
                invalidateConnections()
            }
        }
    }

    private fun releaseIfPinned(host: String) {
        if (!isYouTubeHost(host)) return
        val key = networkKey()
        val serialized = synchronized(this) {
            if (!ipv4Pinned.remove(key)) return
            activeTrials.remove(key)
            serializeConfirmedLocked()
        }
        cooldownUntil[key] = nowMs() + TRIAL_COOLDOWN_MS
        invalidateConnections()
        persist(serialized)
    }

    private fun serializeConfirmedLocked(): String =
        ipv4Pinned.filter { it !in activeTrials && it != UNKNOWN_NETWORK }
            .takeLast(MAX_PERSISTED_NETWORKS)
            .joinToString("\n")

    private fun persist(value: String) {
        runCatching { store?.write(value) }
    }

    internal fun resetForTest() {
        synchronized(this) {
            ipv4Pinned.clear()
            activeTrials.clear()
        }
        cooldownUntil.clear()
        invalidationListeners.clear()
        registeredPools.clear()
        networkKey = { UNKNOWN_NETWORK }
        onConnectionsInvalidated = null
        nowMs = System::currentTimeMillis
        store = null
    }
}
