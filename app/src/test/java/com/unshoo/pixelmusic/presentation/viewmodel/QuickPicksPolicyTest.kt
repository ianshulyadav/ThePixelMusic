package com.unshoo.pixelmusic.presentation.viewmodel

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class QuickPicksPolicyTest {
    @Test fun cachedAndFreshChipsExcludePodcastsAndDuplicates() {
        val chips = musicChips(listOf("all", "Local", "Podcasts", "PODCAST", " Relax ", "relax", ""))
        assertEquals(listOf("All", "Local", "Relax"), chips)
    }

    @Test fun categoryShelvesExcludeHistoryAndPodcasts() {
        assertFalse(isQuickPicksShelf("Listen again"))
        assertFalse(isQuickPicksShelf("Recently played"))
        assertFalse(isQuickPicksShelf("Top podcasts"))
        assertTrue(isQuickPicksShelf("Workout hits"))
    }

    @Test fun refreshUsesUnseenCandidatesThenBackfillsFromSamePool() {
        val pool = listOf("old", "new", "other")
        assertEquals(listOf("new", "other"), prioritizeNewPicks(pool, setOf("old"), 2) { it })
        assertEquals(listOf("new", "other", "old"), prioritizeNewPicks(pool, setOf("old"), 5) { it })
        assertTrue(prioritizeNewPicks(emptyList<String>(), setOf("old"), 5) { it }.isEmpty())
    }
}
