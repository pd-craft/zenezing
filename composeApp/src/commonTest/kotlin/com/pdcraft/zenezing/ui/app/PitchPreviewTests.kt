package com.pdcraft.zenezing.ui.app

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
}
