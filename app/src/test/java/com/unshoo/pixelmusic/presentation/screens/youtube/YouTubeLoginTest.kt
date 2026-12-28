package com.unshoo.pixelmusic.presentation.screens.youtube

import java.io.IOException
import com.unshoo.pixelmusic.data.remote.youtube.SavedYouTubeAccount
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.yield
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import unshoo.ianshulyadav.pixelmusic.innertube.PlaybackAuthState
import unshoo.ianshulyadav.pixelmusic.innertube.models.AccountInfo
import unshoo.ianshulyadav.pixelmusic.innertube.models.response.AccountMenuResponse

class YouTubeLoginTest {
    private val session = PlaybackAuthState(cookie = "SAPISID=test", dataSyncId = "channel")
    private val profile = AccountInfo("Channel", null, "@music", null)

    @Test fun regionalRedirectsStayInsideGoogleAndYouTube() {
        assertEquals(true, isLoginHost("accounts.google.co.in"))
        assertEquals(true, isLoginHost("www.youtube.co.in"))
        assertEquals(true, isLoginHost("accounts.youtube.com"))
        assertEquals(false, isLoginHost("google.com.invalid"))
        assertEquals(false, isLoginHost("notgoogle.co.in"))
    }

    @Test fun approvedSignInCanFinishWithoutMusicPageAndIgnoresTransientSession() = runTest {
        var ready = false
        var verified = 0
        val watcher = launch { watchFreshYouTubeSession({ ready }) { verified++ } }
        delay(6_100)
        assertEquals(0, verified)
        ready = true
        delay(2_000)
        ready = false
        delay(2_000)
        ready = true
        delay(3_000)
        assertEquals(0, verified)
        delay(4_000)
        assertEquals(1, verified)
        watcher.join()
    }

    @Test fun switchingAccountsKeepsInactiveSessionsAndLogoutDoesNotArchiveActive() {
        val a = SavedYouTubeAccount("SAPISID=one", "one", "Same", "@one", "")
        val b = SavedYouTubeAccount("SAPISID=two", "two", "Same", "@two", "")
        val archived = b.inactiveAfterSwitch(a, emptyList())
        val restored = Json.decodeFromString<List<SavedYouTubeAccount>>(Json.encodeToString(archived))
        assertEquals(a.label(), restored.single().label())
        assertEquals(a.session(), restored.single().session())
        assertEquals(listOf(b), a.inactiveAfterSwitch(b, restored))
        val logout = SavedYouTubeAccount("", "", "", "", "")
        assertEquals(archived, logout.inactiveAfterSwitch(b, archived))
    }

    @Test fun signingInAgainDoesNotDuplicateAChannel() {
        val a = SavedYouTubeAccount("SAPISID=one", "one", "First", "@one", "")
        val renewed = SavedYouTubeAccount("SAPISID=new", "one", "Renamed", "@new", "")
        assertEquals(0, renewed.inactiveAfterSwitch(a, emptyList()).size)
        assertEquals(0, renewed.inactiveAfterSwitch(null, listOf(a)).size)
    }

    @Test fun delayedCookieWithStalePageConfigReachesConfirmationWithoutRefresh() = runTest {
        var cookie = PlaybackAuthState.EMPTY
        var lookups = 0
        val login = YouTubeLogin(this, { lookups++; profile }, { _, _ -> error("unexpected save") },
            { _, _ -> error("unexpected activation") })
        val watcher = launch {
            watchMusicSignIn({ true }) { fallback ->
                loginChannelId(false, "stale", fallback)?.let {
                    assertEquals("", it)
                    login.verify(cookie, false)
                }
            }
        }
        delay(5_000)
        assertEquals(LoginStep.Browser, login.login.value)
        cookie = session
        delay(4_000)
        watcher.cancel()
        assertEquals(1, lookups)
        assertEquals(LoginStep.Confirm(profile), login.login.value)
    }

    @Test fun waitsForMusicRedirectAndStopsCheckingWhenCancelled() = runTest {
        var music = false
        val probes = mutableListOf<Boolean>()
        val watcher = launch { watchMusicSignIn({ music }) { probes += it } }
        delay(6_100)
        assertEquals(0, probes.size)
        music = true
        delay(600)
        watcher.cancel()
        delay(4_000)
        assertEquals(listOf(false), probes)
        assertEquals("channel", loginChannelId(true, "channel", false))
        assertNull(loginChannelId(false, "stale", false))
        assertNull(loginChannelId(true, "", false))
    }

    @Test fun onlyContinueSavesAndActivatesOnce() = runTest {
        val calls = mutableListOf<String>()
        val login = YouTubeLogin(this, { calls += "fetch"; profile }, { s, p ->
            assertEquals(session, s)
            assertEquals(profile, p)
            calls += "save"
        }, { _, _ -> calls += "activate" })
        login.verify(session, false)
        login.verify(session, false)
        yield()
        assertEquals(LoginStep.Confirm(profile), login.login.value)
        assertEquals(listOf("fetch"), calls)
        login.connect()
        login.connect()
        yield()
        assertEquals(listOf("fetch", "save", "activate"), calls)
        assertEquals(LoginStep.Connected, login.login.value)
    }

    @Test fun leavingConfirmationDiscardsPendingAccount() = runTest {
        val login = YouTubeLogin(this, { profile }, { _, _ -> error("unexpected save") },
            { _, _ -> error("unexpected activation") })
        login.verify(session, true)
        yield()
        login.returnToBrowser()
        login.connect()
        assertEquals(LoginStep.Browser, login.login.value)
    }

    @Test fun missingSessionAllowsAnotherSignIn() = runTest {
        val login = YouTubeLogin(this, { error("unexpected lookup") }, { _, _ -> }, { _, _ -> })
        login.verify(PlaybackAuthState.EMPTY, false)
        assertEquals(LoginStep.Browser, login.login.value)
        login.verify(PlaybackAuthState.EMPTY, true)
        assertEquals(LoginStep.VerificationFailed, login.login.value)
        login.checkProfile()
        assertEquals(LoginStep.Browser, login.login.value)
    }

    @Test fun timeoutAndStorageFailureCanBeRetried() = runTest {
        var attempts = 0
        var saves = 0
        var activations = 0
        val login = YouTubeLogin(this, {
            if (++attempts == 1) delay(20_000)
            profile
        }, { _, _ -> if (++saves == 1) throw IOException() }, { _, _ -> activations++ })
        login.verify(session, false)
        delay(16_000)
        assertEquals(LoginStep.VerificationFailed, login.login.value)
        login.checkProfile()
        yield()
        login.connect()
        yield()
        assertEquals(LoginStep.Confirm(profile, saveFailed = true), login.login.value)
        assertEquals(0, activations)
        login.connect()
        yield()
        assertEquals(1, activations)
    }

    private fun parse(header: String): AccountInfo? {
        val body = """{"actions":[{"other":{}},{"openPopupAction":{"popup":{"multiPageMenuRenderer":{
            "header":{"activeAccountHeaderRenderer":$header}
        }}}}]}"""
        return Json { ignoreUnknownKeys = true }.decodeFromString<AccountMenuResponse>(body).activeAccount()
    }

    @Test fun findsActiveChannelAfterUnrelatedActions() {
        val account = parse("""{"accountName":{"runs":[{"text":"My "},{"text":"Music"}]},
            "channelHandle":{"simpleText":"@music"},"accountPhoto":{"thumbnails":[{"url":"//example.org/photo"}]}}""")
        assertEquals(AccountInfo("My Music", null, "@music", "https://example.org/photo"), account)
    }

    @Test fun missingPhotoIsOptionalButBlankProfileIsRejected() {
        assertEquals("My Music", parse("""{"accountName":{"simpleText":" My Music "}}""")?.name)
        assertEquals("@music", parse("""{"channelHandle":{"simpleText":"@music"}}""")?.name)
        assertNull(parse("""{"accountName":{"simpleText":" "}}"""))
    }
}
