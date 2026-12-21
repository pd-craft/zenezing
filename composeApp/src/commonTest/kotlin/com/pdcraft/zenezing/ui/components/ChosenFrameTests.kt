package com.pdcraft.zenezing.ui.components

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.pdcraft.zenezing.ui.theme.ChosenFrameStyle
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@Suppress("FunctionName")
class ChosenFrameTests {
    // The glow carries the flash: full at the line's flash, its settled share once the line has settled, linear between.
    @Test
    fun ChosenFrameGlowAlpha_FullAtTheFlash_SettledShareOnceTheLineSettles() {
        assertEquals(1f, chosenFrameGlowAlpha(CHOSEN_FRAME_FLASH_ALPHA, STYLE), TOLERANCE)
        assertEquals(SETTLED_GLOW, chosenFrameGlowAlpha(SETTLED, STYLE), TOLERANCE)
        val halfway = (CHOSEN_FRAME_FLASH_ALPHA + SETTLED) / 2f
        assertEquals((1f + SETTLED_GLOW) / 2f, chosenFrameGlowAlpha(halfway, STYLE), TOLERANCE)
        // Outside the flash's run it stays within the two.
        assertEquals(SETTLED_GLOW, chosenFrameGlowAlpha(0f, STYLE), TOLERANCE)
        assertEquals(1f, chosenFrameGlowAlpha(CHOSEN_FRAME_FLASH_ALPHA + 1f, STYLE), TOLERANCE)
    }

    // The glow's rings stack to the slider glow's quadratic fade at each ring's inner edge: no flat band wider than a ring.
    @Test
    fun GlowRingAlphas_StackToTheQuadraticFade() {
        val alphas = glowRingAlphas(PEAK, RINGS)
        assertEquals(RINGS, alphas.size)
        for (ring in 0 until RINGS) {
            assertTrue(alphas[ring] in 0f..<1f, "ring $ring: ${alphas[ring]}")
            var through = 1f
            for (outer in ring until RINGS) through *= 1f - alphas[outer]
            assertEquals(glowAlphaAt(PEAK, ring.toFloat() / RINGS), 1f - through, TOLERANCE, "ring $ring")
        }
        // At the edge the stack is the peak; the outermost ring alone is the faint end of the fade.
        assertEquals(PEAK * (1f / RINGS) * (1f / RINGS), alphas.last(), TOLERANCE)
    }

    private companion object {
        const val PEAK = 0.8f
        const val RINGS = 40
        const val SETTLED = 0.6f
        const val SETTLED_GLOW = 0.25f
        const val TOLERANCE = 1e-5f
        val STYLE = ChosenFrameStyle(
            width = 2.dp,
            glowReach = 16.dp,
            glowAlpha = 0.5f,
            settledAlpha = SETTLED,
            settledGlowAlpha = SETTLED_GLOW,
            flashMs = 600,
            headerColor = Color.Red,
            favouriteColor = Color.White,
        )
    }
}
