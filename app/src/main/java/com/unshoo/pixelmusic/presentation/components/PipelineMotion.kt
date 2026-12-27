package com.unshoo.pixelmusic.presentation.components

import kotlin.math.abs

/** The connector, node outlines and halftone field share one clock and measured coordinates. */
internal object PipelineMotion {
    const val REST = 2f

    // Leave six radii after Output for the wave to cross the button and settle.
    fun signalY(phase: Float, startY: Float, endY: Float, radius: Float): Float =
        startY - 2f * radius + phase * (endY - startY + 8f * radius)

    fun passage(phase: Float, startY: Float, endY: Float, nodeY: Float, radius: Float): Float {
        if (radius <= 0f || startY < 0f || endY <= startY || nodeY !in startY..endY) return REST
        val offset = (signalY(phase, startY, endY, radius) - nodeY) / radius
        return if (abs(offset) < REST) offset else REST
    }

    // A depression followed by a smaller returning crest, delayed across the mesh.
    fun waterWave(distance: Float, x: Float): Float {
        val t = distance - 1.2f - x * 2.5f
        return pulse(t / 1.2f) - 0.55f * pulse((t - 1.05f) / 0.95f)
    }

    private fun pulse(x: Float): Float {
        val falloff = (1f - x * x).coerceAtLeast(0f)
        return falloff * falloff
    }

    fun morphProgress(passage: Float) = pulse(passage / 1.4f)

    // The wave travels down the node, reaching the outer columns slightly later.
    fun delay(x: Float, y: Float) = y * 0.60f + abs(x) * 0.12f

    fun ripple(passage: Float, delay: Float): Float {
        val t = passage - delay
        return pulse(t / 0.42f) - 0.55f * pulse((t - 0.36f) / 0.30f)
    }
}
