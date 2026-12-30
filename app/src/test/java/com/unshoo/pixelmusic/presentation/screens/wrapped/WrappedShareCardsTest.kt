package com.unshoo.pixelmusic.presentation.screens.wrapped

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import com.unshoo.pixelmusic.data.preferences.WrappedPeriod
import com.unshoo.pixelmusic.presentation.viewmodel.*
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class WrappedShareCardsTest {
    private val recap = WrappedData(
        period = WrappedPeriod(LocalDate.of(2026, 1, 1), monthly = false),
        discoveries = 1, repeatDays = 1, totalMinutes = 10, totalPlays = 2,
        uniqueSongs = 1, uniqueArtists = 1, timeline = emptyList(), peakTimelineLabel = null,
        topSongs = listOf(WrappedSong("1", "Song", "Artist", "cover", 10, 2)),
        topArtists = listOf(WrappedArtist("Artist", "portrait", 10, 2, 1, 100f)),
        topAlbums = listOf(WrappedAlbum("Album", "album", 10, 2)),
        topGenres = listOf(WrappedGenre("Pop", 100f)),
        hourly = List(24) { if (it == 0) 10L else 0L }, peakHour = 0, loudestDay = null,
        activeDays = 1, daysInRange = 365, longestStreakDays = 1,
        longestSessionMinutes = 10, totalSessions = 1, personality = WrappedPersonality.NIGHT_OWL,
    )

    @Test fun artistCardsAvoidStaleFullSizeCacheAndKeepCustomPhotos() {
        val prefix = "https://cdn-images.dzcdn.net/images/artist/example/"
        assertEquals(prefix + "500x500-80.jpg", wrappedArtistImageUrl(prefix + "1000x1000-80.jpg"))
        val custom = "file:///images/1000x1000-custom.jpg"
        assertEquals(custom, wrappedArtistImageUrl(custom))
    }

    @Test fun completeCarouselHasSeparateSpotlightsAndRankings() {
        val cards = recap.cardTypes()
        assertEquals(12, cards.size)
        assertEquals(WrappedCardType.TOP_SONG, cards[2])
        assertEquals(WrappedCardType.TOP_SONGS, cards[3])
        assertEquals(WrappedCardType.TOP_ARTIST, cards[4])
        assertEquals(WrappedCardType.TOP_ARTISTS, cards[5])
        assertTrue(recap.slides.all { cardForSlide(it) in cards })
    }

    @Test fun unavailableCardsAreSkippedAndEveryRemainingSlideCanShare() {
        val sparse = recap.copy(
            topSongs = emptyList(), topArtists = emptyList(), topAlbums = emptyList(),
            topGenres = emptyList(), peakHour = null,
        )
        val cards = sparse.cardTypes()
        assertEquals(listOf(WrappedCardType.INTRO, WrappedCardType.MINUTES, WrappedCardType.HABITS,
            WrappedCardType.PERSONALITY, WrappedCardType.SUMMARY), cards)
        assertTrue(sparse.slides.all { cardForSlide(it) in cards })
    }
}
