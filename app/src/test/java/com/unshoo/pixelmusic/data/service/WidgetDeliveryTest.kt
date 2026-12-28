package com.unshoo.pixelmusic.data.service

import com.unshoo.pixelmusic.data.model.PlayerInfo
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

class WidgetDeliveryTest {
    private val delivery = WidgetDelivery()
    private val song = PlayerInfo(songTitle = "A", albumArtBitmapData = byteArrayOf(1, 2, 3))

    @Test fun titleThenCoverAreDeliveredEvenWithinTheProgressDebounce() = runBlocking {
        val pending = song.copy(songTitle = "B", albumArtBitmapData = null)
        val ready = pending.copy(albumArtBitmapData = byteArrayOf(9))
        val sent = mutableListOf<PlayerInfo>()
        for (state in listOf(song, pending, ready)) delivery.publish(state) { sent.add(it) }
        assertEquals(listOf(song, pending, ready), sent)
    }

    @Test fun newArtWithSameLengthAndEdgesReachesWidget() = runBlocking {
        val changed = song.copy(albumArtBitmapData = byteArrayOf(1, 9, 3))
        assertNotEquals(song, changed)
        val sent = mutableListOf<PlayerInfo>()
        for (state in listOf(song, song.copy(albumArtBitmapData = byteArrayOf(1, 2, 3)), changed)) {
            delivery.publish(state) { sent.add(it) }
        }
        assertEquals(listOf(song, changed), sent)
    }

    @Test fun cancellationAfterPartialWriteDoesNotHideReturnToPreviousSong() = runBlocking {
        val sent = mutableListOf<String>()
        delivery.publish(song) { sent.add(it.songTitle) }
        val job = launch(start = CoroutineStart.UNDISPATCHED) {
            delivery.publish(song.copy(songTitle = "B")) {
                sent.add(it.songTitle)
                awaitCancellation()
            }
        }
        job.cancelAndJoin()
        delivery.publish(song) { sent.add(it.songTitle) }
        assertEquals(listOf("A", "B", "A"), sent)
    }

    @Test fun failedDeliveryCanBeRetried() = runBlocking {
        var attempts = 0
        repeat(3) { delivery.publish(song) { ++attempts > 1 } }
        assertEquals(2, attempts)
    }

    @Test fun smallProgressChangesDoNotHidePauseOrLargeSeeks() = runBlocking {
        val sent = mutableListOf<PlayerInfo>()
        val playing = song.copy(isPlaying = true)
        val seek = playing.copy(currentPositionMs = 3001)
        val paused = seek.copy(isPlaying = false)
        for (state in listOf(playing, playing.copy(currentPositionMs = 3000), seek, paused)) {
            delivery.publish(state) { sent.add(it) }
        }
        assertEquals(listOf(playing, seek, paused), sent)
    }
}
