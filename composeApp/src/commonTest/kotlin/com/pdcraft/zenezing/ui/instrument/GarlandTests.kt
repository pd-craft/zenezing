package com.pdcraft.zenezing.ui.instrument

import com.pdcraft.zenezing.domain.settings.ThemeMode
import com.pdcraft.zenezing.ui.theme.WindowSizeClassBucket
import com.pdcraft.zenezing.ui.theme.themeValuesFor
import kotlin.test.Test
import kotlin.test.assertEquals

@Suppress("FunctionName")
class GarlandTests {
    private val bulbsPerArc = themeValuesFor(WindowSizeClassBucket.Compact, ThemeMode.Christmas).garland!!.bulbsPerArc

    @Test
    fun Arc_ApexSagsByTheLookSag() {
        assertEquals(SAG_PX, garlandArcY(0.5f, SAG_PX), TOLERANCE_PX)
    }

    @Test
    fun Arc_EndsOnTheWireLine() {
        assertEquals(0f, garlandArcY(0f, SAG_PX), TOLERANCE_PX)
        assertEquals(0f, garlandArcY(1f, SAG_PX), TOLERANCE_PX)
    }

    @Test
    fun Garland_BulbsPerArcFromTheLook() {
        val anchors = garlandAnchorsX(centreX0 = CENTRE_X0_PX, dx = PAD_STEP_PX, columns = COLUMNS)
        assertEquals(COLUMNS * bulbsPerArc, garlandBulbs(anchors, SAG_PX, bulbsPerArc).size)
    }

    @Test
    fun Anchors_OneArcPerColumn() {
        val anchors = garlandAnchorsX(centreX0 = CENTRE_X0_PX, dx = PAD_STEP_PX, columns = COLUMNS)
        assertEquals(COLUMNS + 1, anchors.size)
        assertEquals(0f, anchors[0], TOLERANCE_PX)
        for (k in 0 until COLUMNS) assertEquals(PAD_STEP_PX, anchors[k + 1] - anchors[k], TOLERANCE_PX)
    }

    private companion object {
        const val SAG_PX = 16f
        const val COLUMNS = 3
        const val CENTRE_X0_PX = 100f
        const val PAD_STEP_PX = 200f
        const val TOLERANCE_PX = 1e-3f
    }
}
