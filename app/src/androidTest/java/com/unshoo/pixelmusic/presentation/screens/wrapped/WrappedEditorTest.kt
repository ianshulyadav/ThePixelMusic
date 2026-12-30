package com.unshoo.pixelmusic.presentation.screens.wrapped

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.test.core.app.ApplicationProvider
import android.content.Context
import com.unshoo.pixelmusic.R
import com.unshoo.pixelmusic.data.preferences.WrappedPeriod
import com.unshoo.pixelmusic.presentation.viewmodel.*
import com.unshoo.pixelmusic.ui.theme.LocalPixelMusicDarkTheme
import java.time.LocalDate
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class WrappedEditorTest {
    @get:Rule val compose = createComposeRule()

    private val recap = WrappedData(
        period = WrappedPeriod(LocalDate.of(2026, 1, 1), monthly = false),
        discoveries = 1, repeatDays = 1, totalMinutes = 10, totalPlays = 2,
        uniqueSongs = 1, uniqueArtists = 1, timeline = emptyList(), peakTimelineLabel = null,
        topSongs = listOf(WrappedSong("1", "Song", "Artist", null, 10, 2)),
        topArtists = listOf(WrappedArtist("Artist", null, 10, 2, 1, 100f)),
        topAlbums = listOf(WrappedAlbum("Album", null, 10, 2)),
        topGenres = listOf(WrappedGenre("Pop", 100f)),
        hourly = List(24) { if (it == 0) 10L else 0L }, peakHour = 0, loudestDay = null,
        activeDays = 1, daysInRange = 365, longestStreakDays = 1,
        longestSessionMinutes = 10, totalSessions = 1, personality = WrappedPersonality.NIGHT_OWL,
    )

    @Test fun cardSurfaceFollowsThemeWhileEditorIsOpen() {
        val dark = mutableStateOf(false)
        val styles = IntArray(WrappedCardType.entries.size)
        compose.setContent {
            CompositionLocalProvider(LocalPixelMusicDarkTheme provides dark.value) {
                MaterialTheme(colorScheme = if (dark.value) darkColorScheme() else lightColorScheme()) {
                    WrappedShareOverlay(recap, WrappedCardType.INTRO, styles, {}, {})
                }
            }
        }
        val pager = compose.onNode(hasScrollToIndexAction())
        fun backgroundLuminance(): Float {
            val pixels = pager.captureToImage().toPixelMap()
            return pixels[pixels.width / 2, pixels.height / 50].luminance()
        }
        assertTrue(backgroundLuminance() > .7f)
        compose.runOnIdle { dark.value = true }
        assertTrue(backgroundLuminance() < .1f)
        pager.performScrollToIndex(WrappedCardType.CLOCK.ordinal)
        assertTrue(backgroundLuminance() < .1f)
        compose.runOnIdle { dark.value = false }
        assertTrue(backgroundLuminance() > .7f)
    }

    @Test fun installedSocialAppsHaveDirectShareButtons() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val apps = mapOf(
            "com.snapchat.android" to R.string.share_action_snapchat,
            "com.instagram.android" to R.string.share_action_instagram,
        )
        val installed = apps.filterKeys { pkg ->
            runCatching { context.packageManager.getApplicationIcon(pkg) }.isSuccess
        }
        compose.setContent {
            MaterialTheme {
                WrappedShareOverlay(recap, WrappedCardType.INTRO, IntArray(WrappedCardType.entries.size), {}, {})
            }
        }
        installed.values.forEach { id ->
            val matcher = hasContentDescription(context.getString(id)) and hasClickAction()
            compose.waitUntil(5_000) { compose.onAllNodes(matcher).fetchSemanticsNodes().isNotEmpty() }
            compose.onNode(matcher).assertIsDisplayed().assertIsEnabled()
        }
        (apps - installed.keys).values.forEach { id ->
            compose.onNodeWithContentDescription(context.getString(id)).assertDoesNotExist()
        }
    }

    @Test fun swatchesFollowTheVisibleCard() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val styles = mutableStateOf(IntArray(WrappedCardType.entries.size))
        compose.setContent {
            MaterialTheme {
                WrappedShareOverlay(recap, WrappedCardType.INTRO, styles.value, { styles.value = it }, {})
            }
        }
        fun swatch(id: Int) = compose.onNodeWithContentDescription(context.getString(id))
        fun tap(id: Int) {
            swatch(id).performTouchInput { click() }
            swatch(id).assertIsSelected()
        }
        tap(R.string.wrapped_cool)
        val pager = compose.onNode(hasScrollToIndexAction())
        pager.performScrollToIndex(1)
        tap(R.string.wrapped_warm)
        tap(R.string.wrapped_fresh)
        pager.performScrollToIndex(5)
        tap(R.string.wrapped_teal)
        pager.performScrollToIndex(1)
        swatch(R.string.wrapped_fresh).assertIsSelected()
        pager.performScrollToIndex(0)
        swatch(R.string.wrapped_cool).assertIsSelected()
    }
}
