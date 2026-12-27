package com.unshoo.pixelmusic.presentation.components

import kotlin.math.abs

/** The connector, node outlines and halftone field share one clock and measured coordinates. */
internal object PipelineMotion {
    const val REST = 2f

    // Restart at the onset of the Source morph as the last mesh lobe settles.
    private const val MORPH_RADIUS = 1.4f
    private const val WAVE_END = 0.9f + 1.04f * 2f + 1.35f
    fun signalY(phase: Float, startY: Float, endY: Float, radius: Float): Float =
        startY - MORPH_RADIUS * radius + phase * (endY - startY + (MORPH_RADIUS + WAVE_END) * radius)

    fun passage(phase: Float, startY: Float, endY: Float, nodeY: Float, radius: Float): Float {
        if (radius <= 0f || startY < 0f || endY <= startY || nodeY !in startY..endY) return REST
        val offset = (signalY(phase, startY, endY, radius) - nodeY) / radius
        return if (abs(offset) < REST) offset else REST
    }

    // A shallow wave returns to rest without overshooting the mesh.
    fun waterWave(distance: Float, x: Float): Float {
        val t = distance - 0.9f - x * 2f
        val duration = if (t < 0f) 0.9f else 1.35f
        return 0.38f * pulse(t / duration)
    }

    private fun pulse(x: Float): Float {
        val falloff = (1f - x * x).coerceAtLeast(0f)
        return falloff * falloff
    }

    fun morphProgress(passage: Float) = pulse(passage / MORPH_RADIUS)

    // The wave travels down the node, reaching the outer columns slightly later.
    fun delay(x: Float, y: Float) = y * 0.60f + abs(x) * 0.12f

    fun ripple(passage: Float, delay: Float): Float {
        val t = passage - delay
        return pulse(t / 0.42f) - 0.55f * pulse((t - 0.36f) / 0.30f)
    }
}
