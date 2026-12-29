package com.unshoo.pixelmusic.presentation.components.subcomps

import android.content.Context
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.unit.dp
import androidx.media3.common.MediaItem
import androidx.test.core.app.ApplicationProvider
import com.unshoo.pixelmusic.R
import com.unshoo.pixelmusic.utils.MediaItemBuilder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class SpotifyQueueBadgeTest {
    @get:Rule val compose = createComposeRule()

    @Test fun badgesHaveEqualSizeAndDoNotOverlap() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val downloaded = mutableStateOf(false)
        compose.setContent {
            MaterialTheme {
                Box(Modifier.size(42.dp)) {
                    if (downloaded.value) ArtworkDownloadedBadge(Color.Black)
                    ArtworkSpotifyBadge(Color.Black, downloaded.value)
                }
            }
        }
        fun bounds(label: Int) = compose.onNodeWithContentDescription(context.getString(label))
            .fetchSemanticsNode().boundsInRoot
        val single = bounds(R.string.spotify_queue_badge_label)
        compose.runOnIdle { downloaded.value = true }
        val download = bounds(R.string.downloaded_badge_label)
        val spotify = bounds(R.string.spotify_queue_badge_label)
        assertEquals(single, download)
        assertEquals(download.size, spotify.size)
        assertFalse(download.overlaps(spotify))
    }

    @Test fun queueOriginSurvivesShuffleAndDoesNotMarkAnotherOccurrence() {
        val ordinary = MediaItem.Builder().setMediaId("youtube_song").build()
        val seeded = MediaItemBuilder.asSpotifyRecommendation(ordinary)
        val reordered = MediaItemBuilder.withUnshuffledIndex(seeded, 5)
        assertTrue(MediaItemBuilder.isSpotifyRecommendation(reordered))
        assertEquals(5, MediaItemBuilder.unshuffledIndex(reordered))
        assertFalse(MediaItemBuilder.isSpotifyRecommendation(ordinary))
    }
}
