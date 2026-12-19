package com.dpcraft.zenezing.ui.components

import androidx.compose.ui.unit.dp
import com.dpcraft.zenezing.domain.settings.ThemeMode
import com.dpcraft.zenezing.ui.theme.themePresetFor
import kotlin.test.Test
import kotlin.test.assertEquals

// The limits are the Christmas frost look's own (the test reads them from the look, not from a copy).
@Suppress("FunctionName")
class FlakeArtTests {
    private val look = themePresetFor(ThemeMode.Christmas).frost!!

    // Below the star limit a star, at any index.
    @Test
    fun FrostFlakeForm_BelowTheStarLimit_IsAStarAtEveryIndex() {
        val small = look.starBelow - 0.5.dp
        assertEquals(FlakeForm.Star, frostFlakeForm(small, index = 0, look))
        assertEquals(FlakeForm.Star, frostFlakeForm(small, index = 1, look))
    }

    // Between the limits a star and a plate alternate by layout index, so the bar mixes the two.
    @Test
    fun FrostFlakeForm_BetweenTheLimits_StarAndPlateAlternate() {
        val middle = (look.starBelow + look.plateBelow) / 2f
        assertEquals(FlakeForm.Star, frostFlakeForm(middle, index = 0, look))
        assertEquals(FlakeForm.Plate, frostFlakeForm(middle, index = 1, look))
        assertEquals(FlakeForm.Star, frostFlakeForm(middle, index = 2, look))
    }

    // From the plate limit up a dendrite, the big end flake's form at any index.
    @Test
    fun FrostFlakeForm_FromThePlateLimit_IsADendrite() {
        assertEquals(FlakeForm.Dendrite, frostFlakeForm(look.plateBelow, index = 0, look))
        assertEquals(FlakeForm.Dendrite, frostFlakeForm(look.plateBelow, index = 1, look))
        assertEquals(FlakeForm.Dendrite, frostFlakeForm(look.plateBelow + 5.dp, index = 3, look))
    }
}
