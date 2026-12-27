package com.unshoo.pixelmusic.data.feed

import com.unshoo.pixelmusic.data.feed.HomeShelfClassifier.Kind
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import unshoo.ianshulyadav.pixelmusic.innertube.models.AlbumItem
import unshoo.ianshulyadav.pixelmusic.innertube.models.ArtistItem
import unshoo.ianshulyadav.pixelmusic.innertube.models.BrowseEndpoint
import unshoo.ianshulyadav.pixelmusic.innertube.models.PlaylistItem
import unshoo.ianshulyadav.pixelmusic.innertube.models.SongItem
import unshoo.ianshulyadav.pixelmusic.innertube.models.YTItem
import unshoo.ianshulyadav.pixelmusic.innertube.pages.HomePage

class HomeShelfClassifierTest {

    private fun song(id: String, isVideo: Boolean = false) = SongItem(
        id = id, title = "Song $id", artists = emptyList(), thumbnail = "https://x/$id.jpg", isVideo = isVideo
    )

    private fun album(id: String) = AlbumItem(
        browseId = "MPRE$id", playlistId = "OLAK$id", title = "Album $id", artists = null, thumbnail = "https://x/a.jpg"
    )

    private fun playlist(id: String) = PlaylistItem(
        id = id, title = "Mix $id", author = null, songCountText = null, thumbnail = null,
        playEndpoint = null, shuffleEndpoint = null, radioEndpoint = null
    )

    private fun artist(id: String) = ArtistItem(
        id = id, title = "Artist $id", thumbnail = "https://x/ar$id.jpg",
        shuffleEndpoint = null, radioEndpoint = null
    )

    private fun section(
        title: String,
        items: List<YTItem>,
        isListShelf: Boolean = false,
        label: String? = null,
        thumbnail: String? = null,
        moreBrowseId: String? = null,
    ) = HomePage.Section(
        title = title,
        label = label,
        thumbnail = thumbnail,
        endpoint = moreBrowseId?.let { BrowseEndpoint(browseId = it) },
        items = items,
        isListShelf = isListShelf,
    )

    @Test
    fun `localized quick picks shelf is found by its list layout`() {
        val shelf = section("Selección rápida", (1..8).map { song("q$it") }, isListShelf = true)
        assertEquals(Kind.QUICK_PICKS, HomeShelfClassifier.classify(shelf))
    }

    @Test
    fun `localized new releases shelf is found by its browse destination`() {
        val shelf = section("Neuerscheinungen", (1..6).map { album("$it") }, moreBrowseId = "FEmusic_new_releases_albums")
        assertEquals(Kind.NEW_RELEASES, HomeShelfClassifier.classify(shelf))
    }

    @Test
    fun `music video shelf is detected from item metadata, not the title`() {
        val shelf = section("おすすめのミュージック ビデオ", (1..6).map { song("v$it", isVideo = true) })
        assertEquals(Kind.MUSIC_VIDEOS, HomeShelfClassifier.classify(shelf))
    }

    @Test
    fun `album and mix shelves classify by item type`() {
        assertEquals(Kind.ALBUMS, HomeShelfClassifier.classify(section("Álbumes para ti", (1..5).map { album("$it") })))
        assertEquals(
            Kind.MIXES,
            HomeShelfClassifier.classify(section("Mezclas", listOf(playlist("RDTMAK1"), playlist("RDTMAK2"), playlist("RDAMPL3"))))
        )
    }

    @Test
    fun `listen again is recognised by the user strapline and avatar`() {
        val shelf = section("Volver a escuchar", listOf(song("1"), album("2")), label = "Ada", thumbnail = "https://avatar")
        assertEquals(Kind.LISTEN_AGAIN, HomeShelfClassifier.classify(shelf))
    }

    @Test
    fun `english titles still work when structural markers are missing`() {
        assertEquals(Kind.QUICK_PICKS, HomeShelfClassifier.classify(section("Quick picks", (1..4).map { song("$it") })))
        assertEquals(Kind.NEW_RELEASES, HomeShelfClassifier.classify(section("New releases", (1..4).map { album("$it") })))
    }

    @Test
    fun `only the first list shelf of songs is quick picks`() {
        val first = section("A", (1..4).map { song("a$it") }, isListShelf = true)
        val second = section("B", (1..4).map { song("b$it") }, isListShelf = true)
        val kinds = HomeShelfClassifier.classifyAll(listOf(first, second)).map { it.second }
        assertEquals(listOf(Kind.QUICK_PICKS, Kind.OTHER), kinds)
    }

    @Test
    fun `radio mix ids`() {
        assertTrue(HomeShelfClassifier.isRadioMixId("RDTMAK5uy_abc"))
        assertFalse(HomeShelfClassifier.isRadioMixId("PL1234"))
    }

    @Test
    fun `similar to shelf with mixed artists albums and playlists stays OTHER`() {
        val mixed = section(
            "Similar to Anuv Jain",
            listOf(artist("UC1"), artist("UC2"), playlist("PL1"), album("1"), album("2"))
        )
        assertEquals(Kind.OTHER, HomeShelfClassifier.classify(mixed))
        assertTrue(HomeShelfClassifier.isSimilarToShelf(mixed))

        val majorityAlbums = section(
            "Similar to Prateek Kuhad",
            listOf(artist("UC1"), album("1"), album("2"), album("3"))
        )
        assertEquals(Kind.OTHER, HomeShelfClassifier.classify(majorityAlbums))

        val majorityArtists = section(
            "Fans also like",
            listOf(artist("UC1"), artist("UC2"), artist("UC3"), playlist("PL1"))
        )
        assertEquals(Kind.OTHER, HomeShelfClassifier.classify(majorityArtists))
    }

    @Test
    fun `similar to strapline with playlist only items stays OTHER and matches isSimilarToShelf`() {
        val shelf = section(
            title = "Arijit Singh",
            label = "Similar to",
            items = listOf(playlist("PL1"), playlist("PL2")),
            moreBrowseId = "UCt9123456"
        )
        assertTrue(HomeShelfClassifier.isSimilarToShelf(shelf))
        assertEquals(Kind.OTHER, HomeShelfClassifier.classify(shelf))
    }

    @Test
    fun `speed dial shelf is classified from title or strapline even with avatar`() {
        val byTitle = section(
            title = "Speed dial",
            label = "Ada",
            thumbnail = "https://avatar",
            items = listOf(song("s1"), album("1"), playlist("PL1"))
        )
        assertEquals(Kind.SPEED_DIAL, HomeShelfClassifier.classify(byTitle))

        val byLabel = section(
            title = "Your picks",
            label = "Speed dial",
            items = listOf(song("s1"), song("s2"))
        )
        assertEquals(Kind.SPEED_DIAL, HomeShelfClassifier.classify(byLabel))
    }

    @Test
    fun `recap and personal shelves with UC endpoint are never classified as similar to`() {
        val recap = section(
            title = "2026 Recap",
            label = "Your Recap",
            items = listOf(playlist("PL1"), album("1")),
            moreBrowseId = "UCmyOwnChannelId"
        )
        assertFalse(HomeShelfClassifier.isSimilarToShelf(recap))

        val plainRecap = section(
            title = "Recap",
            items = listOf(playlist("PL1")),
            moreBrowseId = "UCmyOwnChannelId"
        )
        assertFalse(HomeShelfClassifier.isSimilarToShelf(plainRecap))
    }

    @Test
    fun `artist spotlight shelves with mixed releases or matching artist songs are detected`() {
        val bayaan = section(
            title = "Bayaan",
            items = listOf(
                SongItem(
                    id = "s1", title = "Teri Tasveer",
                    artists = listOf(unshoo.ianshulyadav.pixelmusic.innertube.models.Artist("Bayaan", "UCbayaan")),
                    thumbnail = "https://x/s1.jpg"
                ),
                album("suno")
            ),
            moreBrowseId = "UCbayaan"
        )
        assertTrue(HomeShelfClassifier.isArtistSpotlightShelf(bayaan))

        val tav = section(
            title = "tav",
            items = listOf(
                SongItem(
                    id = "t1", title = "Tere Aane Se",
                    artists = listOf(unshoo.ianshulyadav.pixelmusic.innertube.models.Artist("tav", "UCtav")),
                    thumbnail = "https://x/t1.jpg"
                ),
                SongItem(
                    id = "t2", title = "Sajna Ve",
                    artists = listOf(unshoo.ianshulyadav.pixelmusic.innertube.models.Artist("tav", "UCtav")),
                    thumbnail = "https://x/t2.jpg"
                )
            )
        )
        assertTrue(HomeShelfClassifier.isArtistSpotlightShelf(tav))

        val listenAgain = section(
            title = "Volver a escuchar",
            label = "Ada",
            thumbnail = "https://avatar",
            items = listOf(song("1"), album("2"))
        )
        assertFalse(HomeShelfClassifier.isArtistSpotlightShelf(listenAgain))
    }

    @Test
    fun `daily discover is never classified as artist spotlight or similar to`() {
        val dailyDiscoverWithUc = section(
            title = "Your daily discover",
            items = listOf(song("d1"), song("d2"), album("a1")),
            moreBrowseId = "UCmyOwnChannelId"
        )
        assertEquals(Kind.DAILY_DISCOVER, HomeShelfClassifier.classify(dailyDiscoverWithUc))
        assertFalse(HomeShelfClassifier.isArtistSpotlightShelf(dailyDiscoverWithUc))
        assertFalse(HomeShelfClassifier.isSimilarToShelf(dailyDiscoverWithUc))
    }
}
