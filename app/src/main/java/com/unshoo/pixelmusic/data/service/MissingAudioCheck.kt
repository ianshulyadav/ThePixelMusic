package com.unshoo.pixelmusic.data.service

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Media3 can report playback before the incoming track's audio selection settles. */
internal class MissingAudioCheck(private val scope: CoroutineScope, private val graceMs: Long = 500L) {
    private var pending: Job? = null

    fun cancel() {
        pending?.cancel()
        pending = null
    }

    fun schedule(stillMissing: () -> Boolean, recover: () -> Unit) {
        cancel()
        pending = scope.launch {
            delay(graceMs)
            if (stillMissing()) recover()
        }
    }
}
