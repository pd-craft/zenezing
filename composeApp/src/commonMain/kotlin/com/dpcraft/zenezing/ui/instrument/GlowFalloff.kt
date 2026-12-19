package com.dpcraft.zenezing.ui.instrument

import com.dpcraft.zenezing.ui.components.glowAlphaAt

/**
 * The alphas of [count] overlapping glow bands, band k (0-based) reaching (k + 1) / [count] of the glow's reach, so that the light
 * they make together falls off quadratically: [peak] in the ring next to the rim, ring j at peak × (1 − j / count)², near zero at the
 * end, so the edge shows no step (owner 2026-12-18, wave 8 P23).
 */
internal fun glowBandAlphas(peak: Float, count: Int): FloatArray {
    val alphas = FloatArray(count)
    var outer = 0f
    for (band in count - 1 downTo 0) {
        val ring = glowAlphaAt(peak, band.toFloat() / count)
        alphas[band] = 1f - (1f - ring) / (1f - outer)
        outer = ring
    }
    return alphas
}
