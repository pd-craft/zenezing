package com.pdcraft.zenezing.ui.theme

import androidx.compose.ui.graphics.Color
import kotlin.test.Test
import kotlin.test.assertEquals

// The shade keeps this share of each channel (FESTIVE_SHADE_SHARE in FestiveLooks.kt).
private const val SHADE_SHARE = 0.7f

// One 8-bit step: a packed sRGB colour rounds each channel to it.
private const val CHANNEL_STEP = 1f / 255f

@Suppress("FunctionName")
class ChristmasPaletteTests {
    @Test
    fun FestiveShade_KeepsItsShareOfEachChannelAndTheAlpha() {
        val shade = festiveShade(Color(red = 1f, green = 0.5f, blue = 0.2f, alpha = 0.4f))
        assertEquals(SHADE_SHARE, shade.red, CHANNEL_STEP)
        assertEquals(0.5f * SHADE_SHARE, shade.green, CHANNEL_STEP)
        assertEquals(0.2f * SHADE_SHARE, shade.blue, CHANNEL_STEP)
        assertEquals(0.4f, shade.alpha, CHANNEL_STEP)
    }
}
