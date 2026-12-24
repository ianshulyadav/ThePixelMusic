package com.unshoo.pixelmusic.data.remote.youtube.playback

import io.mockk.every
import io.mockk.mockk
import okhttp3.Interceptor
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import java.net.ConnectException
import java.net.InetAddress
import java.net.NoRouteToHostException

class YouTubeAddressFamilyTest {

    private class MemoryStore(var value: String? = null) : YouTubeAddressFamily.Store {
        var writes = 0
        override fun read(): String? = value
        override fun write(value: String) {
            writes++
            this.value = value
        }
    }

    private val ipv4 = InetAddress.getByAddress("rr1.googlevideo.com", byteArrayOf(142.toByte(), 250.toByte(), 1, 1))
    private val ipv6 = InetAddress.getByAddress(
        "rr1.googlevideo.com",
        byteArrayOf(0x20, 0x01, 0x48, 0x60, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 1),
    )

    @BeforeEach
    fun setUp() {
        YouTubeAddressFamily.resetForTest()
    }

    @AfterEach
    fun tearDown() {
        YouTubeAddressFamily.resetForTest()
    }

    @Test
    fun matchesOnlyYouTubeDomains() {
        assertTrue(YouTubeAddressFamily.isYouTubeHost("googlevideo.com"))
        assertTrue(YouTubeAddressFamily.isYouTubeHost("rr1---sn-abc.googlevideo.com"))
        assertTrue(YouTubeAddressFamily.isYouTubeHost("MUSIC.YOUTUBE.COM"))
        assertTrue(YouTubeAddressFamily.isYouTubeHost("youtubei.googleapis.com"))
        assertTrue(YouTubeAddressFamily.isYouTubeHost("www.youtube-nocookie.com"))
        assertFalse(YouTubeAddressFamily.isYouTubeHost("notgooglevideo.com"))
        assertFalse(YouTubeAddressFamily.isYouTubeHost("example.com"))
        assertFalse(YouTubeAddressFamily.isYouTubeHost("aac.saavncdn.com"))
    }

    @Test
    fun filtersOnlyYouTubeHostsAndFallsBackWhenNoIpv4Exists() {
        YouTubeAddressFamily.networkKey = { "net-a" }
        assertEquals(listOf(ipv6, ipv4), YouTubeAddressFamily.filterAddresses("rr1.googlevideo.com", listOf(ipv6, ipv4)))

        assertNotNull(YouTubeAddressFamily.beginTrial())
        assertEquals(listOf(ipv4), YouTubeAddressFamily.filterAddresses("rr1.googlevideo.com", listOf(ipv6, ipv4)))
        assertEquals(listOf(ipv6, ipv4), YouTubeAddressFamily.filterAddresses("example.com", listOf(ipv6, ipv4)))
        assertEquals(listOf(ipv6), YouTubeAddressFamily.filterAddresses("rr1.googlevideo.com", listOf(ipv6)))
    }

    @Test
    fun successfulTrialPersistsKnownNetworkAndExcludesUnknown() {
        val store = MemoryStore()
        var invalidated = 0
        YouTubeAddressFamily.install(store)
        YouTubeAddressFamily.onConnectionsInvalidated = { invalidated++ }

        YouTubeAddressFamily.networkKey = { YouTubeAddressFamily.UNKNOWN_NETWORK }
        val unknownTrial = YouTubeAddressFamily.beginTrial()
        assertEquals(YouTubeAddressFamily.UNKNOWN_NETWORK, unknownTrial)
        assertTrue(YouTubeAddressFamily.isIpv4Only())
        YouTubeAddressFamily.endTrial(unknownTrial!!, succeeded = true)
        assertEquals("", store.value)
        assertEquals(1, invalidated)

        YouTubeAddressFamily.networkKey = { "wifi-1" }
        val knownTrial = YouTubeAddressFamily.beginTrial()
        assertEquals("wifi-1", knownTrial)
        assertNull(YouTubeAddressFamily.beginTrial())
        YouTubeAddressFamily.endTrial(knownTrial!!, succeeded = true)
        assertEquals("wifi-1", store.value)
        assertEquals(2, invalidated)

        // Restore in a clean instance
        YouTubeAddressFamily.resetForTest()
        YouTubeAddressFamily.install(store)
        YouTubeAddressFamily.networkKey = { "wifi-1" }
        assertTrue(YouTubeAddressFamily.isIpv4Only())
        YouTubeAddressFamily.networkKey = { "wifi-2" }
        assertFalse(YouTubeAddressFamily.isIpv4Only())
    }

    @Test
    fun failedTrialUnpinsEvictsAndStartsCooldown() {
        val store = MemoryStore()
        var now = 10_000L
        var invalidated = 0
        YouTubeAddressFamily.install(store)
        YouTubeAddressFamily.nowMs = { now }
        YouTubeAddressFamily.networkKey = { "cell-1" }
        YouTubeAddressFamily.onConnectionsInvalidated = { invalidated++ }

        val trial = YouTubeAddressFamily.beginTrial()
        assertEquals("cell-1", trial)
        assertTrue(YouTubeAddressFamily.isIpv4Only())
        assertEquals(1, invalidated)

        YouTubeAddressFamily.endTrial(trial!!, succeeded = false)
        assertFalse(YouTubeAddressFamily.isIpv4Only())
        assertEquals(2, invalidated)
        assertEquals(0, store.writes)

        // Blocked during 30-minute cooldown
        assertNull(YouTubeAddressFamily.beginTrial())
        now += 30 * 60 * 1000L - 1
        assertNull(YouTubeAddressFamily.beginTrial())
        now += 1
        assertEquals("cell-1", YouTubeAddressFamily.beginTrial())
    }

    @Test
    fun connectGuardReleasesPinOnConnectOrRouteFailureForYouTubeHost() {
        val store = MemoryStore("net-1")
        YouTubeAddressFamily.install(store)
        YouTubeAddressFamily.networkKey = { "net-1" }
        assertTrue(YouTubeAddressFamily.isIpv4Only())

        fun fakeChain(url: String, onProceed: (Request) -> Response): Interceptor.Chain {
            val req = Request.Builder().url(url).build()
            return mockk {
                every { request() } returns req
                every { proceed(any()) } answers { onProceed(firstArg()) }
            }
        }

        val failingChain = fakeChain("https://rr1.googlevideo.com/videoplayback") {
            throw ConnectException("unreachable")
        }
        assertThrows<ConnectException> { YouTubeAddressFamily.connectGuard.intercept(failingChain) }
        assertFalse(YouTubeAddressFamily.isIpv4Only())
        assertEquals("", store.value)

        // Non-YouTube host does not release pin
        YouTubeAddressFamily.resetForTest()
        val store2 = MemoryStore("net-2")
        YouTubeAddressFamily.install(store2)
        YouTubeAddressFamily.networkKey = { "net-2" }
        val nonYtChain = fakeChain("https://example.com/audio") {
            throw NoRouteToHostException("no route")
        }
        assertThrows<NoRouteToHostException> { YouTubeAddressFamily.connectGuard.intercept(nonYtChain) }
        assertTrue(YouTubeAddressFamily.isIpv4Only())

        // Passing request succeeds untouched
        val okChain = fakeChain("https://rr1.googlevideo.com/videoplayback") { request ->
            Response.Builder()
                .request(request)
                .protocol(Protocol.HTTP_1_1)
                .code(200)
                .message("OK")
                .body("".toResponseBody())
                .build()
        }
        assertEquals(200, YouTubeAddressFamily.connectGuard.intercept(okChain).code)
    }

    @Test
    fun invalidationFansOutToMultipleListenersPoolsAndSupportsUnsubscribe() {
        val events = mutableListOf<String>()
        val pool = mockk<okhttp3.ConnectionPool>(relaxed = true)
        YouTubeAddressFamily.networkKey = { "wifi-fanout" }
        YouTubeAddressFamily.onConnectionsInvalidated = { events.add("legacy") }
        val unsubscribe = YouTubeAddressFamily.addConnectionInvalidationListener { events.add("listener1") }
        YouTubeAddressFamily.addConnectionInvalidationListener { throw IllegalStateException("boom") }
        YouTubeAddressFamily.addConnectionInvalidationListener { events.add("listener2") }
        YouTubeAddressFamily.registerConnectionPool(pool)

        val trial = YouTubeAddressFamily.beginTrial()
        assertNotNull(trial)
        assertEquals(listOf("legacy", "listener1", "listener2"), events)
        io.mockk.verify(exactly = 1) { pool.evictAll() }

        events.clear()
        unsubscribe()
        YouTubeAddressFamily.endTrial(trial!!, succeeded = false)
        assertEquals(listOf("legacy", "listener2"), events)
        io.mockk.verify(exactly = 2) { pool.evictAll() }
    }
}
