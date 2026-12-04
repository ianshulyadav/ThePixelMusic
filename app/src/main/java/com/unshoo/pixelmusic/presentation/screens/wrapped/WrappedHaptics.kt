package com.unshoo.pixelmusic.presentation.screens.wrapped

import android.content.Context
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager

/**
 * A rising buzz for Wrapped's counters: soft ticks that grow stronger and closer together as the
 * number climbs, ending in a firm click when it lands. Returns a function that stops it.
 */
internal fun playRisingHaptic(context: Context, durationMs: Long): () -> Unit {
    val vibrator = vibratorOf(context)?.takeIf { it.hasVibrator() } ?: return {}
    val effect = risingComposition(vibrator, durationMs) ?: risingWaveform(vibrator, durationMs) ?: return {}
    runCatching { vibrator.vibrate(effect) }
    return { runCatching { vibrator.cancel() } }
}

private fun vibratorOf(context: Context): Vibrator? =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        (context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager)?.defaultVibrator
    } else {
        @Suppress("DEPRECATION")
        context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
    }

/** Crisp haptic ticks, on phones that support haptic primitives. */
private fun risingComposition(vibrator: Vibrator, durationMs: Long): VibrationEffect? {
    val tick = VibrationEffect.Composition.PRIMITIVE_TICK
    val click = VibrationEffect.Composition.PRIMITIVE_CLICK
    if (!vibrator.areAllPrimitivesSupported(tick, click)) return null
    val composition = VibrationEffect.startComposition()
    // Ticks come closer together as they grow stronger.
    val gaps = (0 until TICKS).map { i -> 1f - i / TICKS.toFloat() * 0.6f }
    val unit = durationMs / gaps.sum()
    gaps.forEachIndexed { i, gap ->
        val scale = 0.08f + 0.72f * (i / (TICKS - 1f))
        composition.addPrimitive(tick, scale, if (i == 0) 0 else (gap * unit).toInt())
    }
    composition.addPrimitive(click, 1f, 40)
    return composition.compose()
}

/** A smooth swell from faint to strong, on phones that can vary vibration strength. */
private fun risingWaveform(vibrator: Vibrator, durationMs: Long): VibrationEffect? {
    if (!vibrator.hasAmplitudeControl()) return null
    val steps = 20
    val step = (durationMs / steps).coerceAtLeast(10L)
    val timings = LongArray(steps) { step }
    val amplitudes = IntArray(steps) { i -> (12 + (243 * (i + 1) / steps.toFloat())).toInt().coerceIn(1, 255) }
    return VibrationEffect.createWaveform(timings, amplitudes, -1)
}

private const val TICKS = 18
