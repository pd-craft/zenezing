package com.pdcraft.zenezing.domain.settings

import kotlin.test.Test
import kotlin.test.assertEquals

@Suppress("FunctionName")
class LayerStartsTests {
    // The owner's values (2026-12-23).
    @Test
    fun Defaults_MediumFrom43_LoudFrom105() {
        assertEquals(43, Settings.DEFAULT_MEDIUM_FROM)
        assertEquals(105, Settings.DEFAULT_LOUD_FROM)
    }

    // Soft and medium each keep at least one strength: medium starts in 2..126, loud above medium and at most 127.
    @Test
    fun Clamp_SoftAndMediumKeepAStrength() {
        assertEquals(2, Settings.clampMediumFrom(1))
        assertEquals(2, Settings.clampMediumFrom(-5))
        assertEquals(126, Settings.clampMediumFrom(127))
        assertEquals(60, Settings.clampMediumFrom(60))
        assertEquals(61, Settings.clampLoudFrom(40, mediumFrom = 60))
        assertEquals(61, Settings.clampLoudFrom(60, mediumFrom = 60))
        assertEquals(127, Settings.clampLoudFrom(200, mediumFrom = 60))
        assertEquals(90, Settings.clampLoudFrom(90, mediumFrom = 60))
    }
}
