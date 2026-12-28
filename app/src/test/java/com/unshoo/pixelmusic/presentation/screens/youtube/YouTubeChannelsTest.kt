package com.unshoo.pixelmusic.presentation.screens.youtube

import com.unshoo.pixelmusic.data.remote.youtube.SavedYouTubeAccount
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.yield
import kotlinx.serialization.json.Json
import org.junit.Assert.*
import org.junit.Test
import unshoo.ianshulyadav.pixelmusic.innertube.PlaybackAuthState
import unshoo.ianshulyadav.pixelmusic.innertube.models.AccountInfo
import unshoo.ianshulyadav.pixelmusic.innertube.models.response.YouTubeChannel
import unshoo.ianshulyadav.pixelmusic.innertube.models.response.parseYouTubeChannels

class YouTubeChannelsTest {
    private val login = PlaybackAuthState(cookie = "SAPISID=test", dataSyncId = "123")
    private val personal = YouTubeChannel("Music", "@personal", null, null, "123", true)
    private val brand = YouTubeChannel("Music", "@brand", null, "456", "123", false)
    private val profile = AccountInfo("Music", null, "@brand", null)

    @Test fun parsesChannelSwitcherWithoutMixingOtherGoogleAccounts() {
        val response = Json.parseToJsonElement("""{"actions":[{"accountItemSectionRenderer":{"contents":[
            {"accountItem":{"accountName":{"simpleText":"Music"},"channelHandle":{"simpleText":"@personal"},
                "isSelected":true,"serviceEndpoint":{"selectActiveIdentityEndpoint":{"supportedTokens":[
                    {"datasyncIdToken":{"datasyncId":"123||"}}]}}}},
            {"accountItemRenderer":{"accountName":{"runs":[{"text":"Music"}]},"channelHandle":{"simpleText":"@brand"},
                "serviceEndpoint":{"selectActiveIdentityEndpoint":{"supportedTokens":[
                    {"pageIdToken":{"pageId":"456"}},{"datasyncIdToken":{"datasyncId":"456||123"}}]}}}},
            {"accountItem":{"accountName":{"simpleText":"Wrong login"},"serviceEndpoint":{"selectActiveIdentityEndpoint":{
                "supportedTokens":[{"datasyncIdToken":{"datasyncId":"999||888"}}]}}}},
            {"accountItem":{"accountName":{"simpleText":"Removed"},"isDisabled":true,"pageId":"777"}},
            {"accountItem":{"accountName":{"simpleText":"Duplicate"},"pageId":"456"}}
        ]}},{"accountItemSectionRenderer":{"contents":[{"accountItem":{"accountName":{"simpleText":"Other"},"pageId":"789"}}]}}]}""")
        assertEquals(listOf(personal, brand), parseYouTubeChannels(response))
    }

    @Test fun findsBrandsInSeparateSectionsAndKeepsSpacesInNames() {
        val response = Json.parseToJsonElement("""{"contents":[
            {"accountItemSectionRenderer":{"contents":[{"accountItem":{
                "accountName":{"simpleText":"Personal"},"isSelected":true,
                "serviceEndpoint":{"selectActiveIdentityEndpoint":{"supportedTokens":[
                    {"datasyncIdToken":{"datasyncId":"123||"}}]}}}}]}},
            {"accountItemSectionRenderer":{"contents":[{"accountItem":{
                "accountName":{"runs":[{"text":"My "},{"text":"Music"}]},
                "serviceEndpoint":{"selectActiveIdentityEndpoint":{"supportedTokens":[
                    {"datasyncIdToken":{"datasyncId":"456||123"}}]}}}}]}}
        ]}""")
        val choices = parseYouTubeChannels(response)
        assertEquals(listOf("Personal", "My Music"), choices.map { it.name })
        assertEquals("456", choices.last().pageId)
    }

    @Test fun currentBrandSwitchesBackToPersonalWithoutNewLogin() = runTest {
        var active = brand.sessionFor(login)
        val flow = YouTubeLogin(this, { profile.copy(channelHandle = "@personal") },
            { _, _ -> }, { s, _ -> active = s }, { listOf(personal, brand) })
        flow.verify(active, manual = true, switchCurrent = true)
        yield()
        assertEquals(1, (flow.login.value as LoginStep.PickChannel).current)
        flow.chooseChannel(0)
        yield()
        assertEquals("456", active.pageId)
        flow.connect()
        yield()
        assertEquals(login, active)
    }

    @Test fun pageIdentitySurvivesRestoreAndClearsOnPersonalChannel() {
        val session = brand.sessionFor(login)
        assertEquals("456", session.pageId)
        assertEquals("456", session.dataSyncId)
        assertEquals("456", login.copy(dataSyncId = "456||123").normalized().pageId)
        assertNull(login.copy(dataSyncId = "123||").normalized().pageId)
        val saved = SavedYouTubeAccount(login.cookie!!, "456", brand.name, "@brand", "", pageId = "456")
        assertEquals(session, saved.session())
        assertEquals(login, personal.sessionFor(session))
        assertTrue(saved.inactiveAfterSwitch(SavedYouTubeAccount(login.cookie!!, "123", "Music", "@personal", ""), emptyList()).isEmpty())
    }

    @Test fun freshLoginPicksAndVerifiesBrandBeforeContinue() = runTest {
        var activated: PlaybackAuthState? = null
        var saves = 0
        val flow = YouTubeLogin(this, { assertEquals("456", it.pageId); profile },
            { _, _ -> saves++ }, { s, _ -> activated = s }, { listOf(personal, brand) })
        flow.verify(login, false)
        yield()
        assertTrue(flow.login.value is LoginStep.PickChannel)
        flow.chooseChannel(1)
        yield()
        assertEquals(LoginStep.Confirm(profile), flow.login.value)
        assertEquals(0, saves)
        assertNull(activated)
        flow.connect()
        yield()
        assertEquals(1, saves)
        assertEquals(brand.sessionFor(login), activated)
    }

    @Test fun wrongHandleWithSameNameDoesNotReplaceCurrentChannel() = runTest {
        val flow = YouTubeLogin(this, { profile.copy(channelHandle = "@personal") },
            { _, _ -> error("unexpected save") }, { _, _ -> error("unexpected switch") }, { listOf(personal, brand) })
        flow.verify(login, true, switchCurrent = true)
        yield()
        assertEquals(0, (flow.login.value as LoginStep.PickChannel).current)
        flow.chooseChannel(1)
        yield()
        assertEquals(LoginStep.VerificationFailed, flow.login.value)
        assertTrue(flow.backToChannels())
        flow.returnToBrowser()
        flow.connect()
        assertEquals(LoginStep.Browser, flow.login.value)
    }

    @Test fun cancellingDuringDiscoveryIgnoresLateResults() = runTest {
        val flow = YouTubeLogin(this, { error("unexpected lookup") }, { _, _ -> }, { _, _ -> },
            { delay(100); listOf(personal, brand) })
        flow.verify(login, true)
        yield()
        flow.returnToBrowser()
        delay(200)
        assertEquals(LoginStep.Browser, flow.login.value)
    }
}
