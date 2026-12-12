package com.unshoo.pixelmusic.presentation.screens.search.components

import com.unshoo.pixelmusic.data.model.SearchHistoryItem
import com.unshoo.pixelmusic.data.preferences.RecentSearchPick
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class RecentSearchesTest {
    @Test
    fun matchingPickReplacesBothQueriesAndKeepsLatestTime() {
        val song = RecentSearchPick(RecentSearchPick.Type.SONG, "1", "Improve", "Bintu Pabra", null, 2)
        val latest = SearchHistoryItem(query = " improve ", timestamp = 4)
        val other = SearchHistoryItem(query = "berang", timestamp = 3)
        val history = listOf(latest, other, SearchHistoryItem(query = "IMPROVE", timestamp = 1))

        val entries = mergeRecentSearches(listOf(song), history)

        assertEquals(listOf(RecentSearchEntry.Pick(song, latest), RecentSearchEntry.Query(other)), entries)
        assertEquals(4L, entries.first().timestamp)
        assertEquals(2, mergeRecentSearches(emptyList(), history).size)
    }
}
