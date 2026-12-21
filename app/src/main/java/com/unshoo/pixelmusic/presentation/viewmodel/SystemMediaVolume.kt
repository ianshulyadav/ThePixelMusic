package com.unshoo.pixelmusic.presentation.viewmodel

import android.content.Context
import android.database.ContentObserver
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

internal fun volumeFraction(step: Int, max: Int): Float =
    if (max > 0) step.coerceIn(0, max).toFloat() / max else 0f

internal fun volumeStep(fraction: Float, max: Int): Int =
    (fraction.coerceIn(0f, 1f) * max.coerceAtLeast(0)).roundToInt()

/** Phone and Bluetooth output use the Android media stream, independent of effects and fades. */
internal class SystemMediaVolume(context: Context, scope: CoroutineScope) {
    private val audio = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private val resolver = context.contentResolver
    private val stream = AudioManager.STREAM_MUSIC
    private val current = MutableStateFlow(0f)
    val level = current.asStateFlow()

    init {
        scope.launch {
            current.subscriptionCount.map { it > 0 }.distinctUntilChanged().collectLatest { visible ->
                if (visible) observe()
            }
        }
    }

    private suspend fun observe() {
        val handler = Handler(Looper.getMainLooper())
        val settings = object : ContentObserver(handler) {
            override fun onChange(selfChange: Boolean) = refresh()
        }
        val devices = object : AudioDeviceCallback() {
            override fun onAudioDevicesAdded(addedDevices: Array<out AudioDeviceInfo>) = refresh()
            override fun onAudioDevicesRemoved(removedDevices: Array<out AudioDeviceInfo>) = refresh()
        }
        val watchingSettings = runCatching {
            resolver.registerContentObserver(Settings.System.CONTENT_URI, true, settings)
        }.isSuccess
        val watchingDevices = runCatching { audio.registerAudioDeviceCallback(devices, handler) }.isSuccess
        try {
            refresh()
            awaitCancellation()
        } finally {
            if (watchingSettings) runCatching { resolver.unregisterContentObserver(settings) }
            if (watchingDevices) runCatching { audio.unregisterAudioDeviceCallback(devices) }
        }
    }

    private fun refresh() {
        runCatching { current.value = volumeFraction(audio.getStreamVolume(stream), audio.getStreamMaxVolume(stream)) }
    }

    fun set(fraction: Float) {
        if (!fraction.isFinite()) return
        runCatching {
            val max = audio.getStreamMaxVolume(stream)
            if (max > 0 && !audio.isVolumeFixed) {
                val target = volumeStep(fraction, max)
                if (target != audio.getStreamVolume(stream)) audio.setStreamVolume(stream, target, 0)
            }
        }
        // The device may clamp or reject a volume request.
        refresh()
    }
}
