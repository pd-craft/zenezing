package com.pdcraft.zenezing.ui.fx

import com.pdcraft.zenezing.domain.settings.Settings
import com.pdcraft.zenezing.domain.touch.HitStrength
import kotlin.test.Test
import kotlin.test.assertEquals

@Suppress("FunctionName")
class PitchPreviewTests {
    @Test
    fun PreviewStrength_DefaultsToMediumLayerAtFullLevel() {
        val starts = HitStrength.packLayerStarts(Settings.DEFAULT_MEDIUM_FROM, Settings.DEFAULT_LOUD_FROM)
        assertEquals(HitStrength.MEDIUM, HitStrength.layer(DEFAULT_PITCH_PREVIEW_STRENGTH, starts))
        assertEquals(HitStrength.LOUD, HitStrength.layer(DEFAULT_PITCH_PREVIEW_STRENGTH + 1, starts))
    }

    @Test
    fun SignedFormatting_UsesGlyphsAndOmitsSignAtZero() {
        val glyphs = NumberGlyphs(decimalSeparator = ".", minus = "−", plus = "+")
        assertEquals("0", formatSignedInt(0, glyphs))
        assertEquals("+12", formatSignedInt(12, glyphs))
        assertEquals("−50", formatSignedInt(-50, glyphs))
    }
}
