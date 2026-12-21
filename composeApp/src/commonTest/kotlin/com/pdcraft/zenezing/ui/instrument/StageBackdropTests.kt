package com.pdcraft.zenezing.ui.instrument

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@Suppress("FunctionName")
class StageBackdropTests {
    @Test
    fun MoonCentre_IsInsetFromTheTopRightCorner() {
        assertEquals(Offset(300f, 40f), moonCentre(widthPx = 360f, fromRightPx = 60f, fromTopPx = 40f))
    }

    // Radius 20 and reach 60 over 9 stops: a stop every 10 px from the centre, the rim at stop 2.
    @Test
    fun GlowColors_PeakUpToTheRim_ThenFallQuadraticallyToZeroAtTheReach() {
        val colors = moonGlowColors(GLOW, PEAK, radiusPx = 20f, reachPx = 60f, stops = 9)
        assertEquals(9, colors.size)
        for (i in 0..2) assertEquals(PEAK, colors[i].alpha, TOLERANCE, "stop $i")
        // Stop 5 is 30 px past the rim, half the reach: a quarter of the peak.
        assertEquals(PEAK / 4f, colors[5].alpha, TOLERANCE)
        assertEquals(0f, colors.last().alpha, TOLERANCE)
        for (i in 1 until colors.size) assertTrue(colors[i].alpha <= colors[i - 1].alpha, "stop $i")
        for (c in colors) assertEquals(GLOW.copy(alpha = c.alpha), c)
    }

    private companion object {
        val GLOW = Color(0xFFFFF2C8)
        const val PEAK = 0.6f
        // Colour alphas are stored in 8 bits.
        const val TOLERANCE = 0.005f
        const val MIN_HALO_STOPS = 20f
    }
}
