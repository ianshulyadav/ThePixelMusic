package com.unshoo.pixelmusic

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PixelMusicSiteLinkTest {

    @Test
    fun resolvesWrappedLinksAcrossApexWwwTrailingSlashAndCase() {
        assertEquals(
            PixelMusicSiteLink.WRAPPED,
            resolvePixelMusicSiteLink("https", "pixelmusic.me", "/wrapped")
        )
        assertEquals(
            PixelMusicSiteLink.WRAPPED,
            resolvePixelMusicSiteLink("https", "www.pixelmusic.me", "/wrapped")
        )
        assertEquals(
            PixelMusicSiteLink.WRAPPED,
            resolvePixelMusicSiteLink("https", "pixelmusic.me", "/wrapped/")
        )
        assertEquals(
            PixelMusicSiteLink.WRAPPED,
            resolvePixelMusicSiteLink("HTTPS", "PIXELMUSIC.ME", "/WRAPPED")
        )
    }

    @Test
    fun preservesDiscordJoinAndListenLinks() {
        assertEquals(
            PixelMusicSiteLink.DISCORD_JOIN,
            resolvePixelMusicSiteLink("https", "pixelmusic.me", "/_discord/join")
        )
        assertEquals(
            PixelMusicSiteLink.LISTEN,
            resolvePixelMusicSiteLink("https", "www.pixelmusic.me", "/listen")
        )
    }

    @Test
    fun rejectsUnsupportedSchemesHostsAndPaths() {
        assertNull(resolvePixelMusicSiteLink("http", "pixelmusic.me", "/wrapped"))
        assertNull(resolvePixelMusicSiteLink("https", "evil.example", "/wrapped"))
        assertNull(resolvePixelMusicSiteLink("https", "pixelmusic.me", "/wrapped-extra"))
        assertNull(resolvePixelMusicSiteLink("https", "pixelmusic.me", "/"))
        assertNull(resolvePixelMusicSiteLink("https", "pixelmusic.me", null))
    }
}
