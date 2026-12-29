package com.unshoo.pixelmusic.presentation.viewmodel

import com.unshoo.pixelmusic.data.model.Song
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SpotifyQueueUndoTest {
    @Test fun pendingUndoRestoresOnlyLatestEntryWithoutAController() = runTest {
        val holder = QueueUndoStateHolder()
        var ui = PlayerUiState()
        val restored = mutableListOf<Int>()
        fun update(change: (PlayerUiState) -> PlayerUiState) { ui = change(ui) }
        for (i in 1..2) {
            val pending = Song.emptySong().copy(id = "spotify_pending_$i", isSpotifyRecommendation = true)
            holder.showUndo(this, pending, i, ::update) { restored.add(i) }
        }
        assertTrue(ui.showQueueItemUndoBar)
        holder.undoRemoveSongFromQueue(null, { ui }, ::update)
        holder.undoRemoveSongFromQueue(null, { ui }, ::update)
        assertEquals(listOf(2), restored)
        assertFalse(ui.showQueueItemUndoBar)
    }
}
