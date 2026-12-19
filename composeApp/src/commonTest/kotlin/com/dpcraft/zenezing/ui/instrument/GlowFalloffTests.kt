package com.dpcraft.zenezing.ui.instrument

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@Suppress("FunctionName")
class GlowFalloffTests {
    // The bands over each ring, laid one on another, give peak × (1 − ring / count)²: the peak at the rim, near zero at the end.
    @Test
    fun Bands_StackToAQuadraticFalloff_FaintAtTheEnd() {
        val alphas = glowBandAlphas(PEAK, COUNT)
        for (ring in 0 until COUNT) {
            var through = 1f
            for (band in ring until COUNT) through *= 1f - alphas[band]
            val share = 1f - ring.toFloat() / COUNT
            assertEquals(PEAK * share * share, 1f - through, TOLERANCE, "ring $ring")
        }
        assertEquals(PEAK / (COUNT * COUNT), alphas[COUNT - 1], TOLERANCE)
        for (band in 0 until COUNT) assertTrue(alphas[band] in 0f..1f, "band $band ${alphas[band]}")
    }

    private companion object {
        const val PEAK = 0.55f
        const val COUNT = 6
        const val TOLERANCE = 1e-5f
    }
}
