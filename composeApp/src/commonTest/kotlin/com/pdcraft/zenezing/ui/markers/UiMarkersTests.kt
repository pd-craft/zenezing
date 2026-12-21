package com.pdcraft.zenezing.ui.markers

import kotlin.test.Test
import kotlin.test.assertEquals

@Suppress("FunctionName")
class UiMarkersTests {
    @Test
    fun Marker_InstrumentAndFocusLines() {
        assertEquals("ZENEZING ui: instrument showing=1", instrumentMarker(showing = true))
        assertEquals("ZENEZING ui: instrument showing=0", instrumentMarker(showing = false))
        assertEquals("ZENEZING ui: focus=1", focusMarker(focused = true))
        assertEquals("ZENEZING ui: focus=0", focusMarker(focused = false))
    }

    @Test
    fun Marker_TargetLine() {
        assertEquals(
            "ZENEZING ui: target name=bankRow.cello x=120.5 y=600.0 w=300 h=96",
            targetMarker(name = "bankRow.cello", screenX = 120.5f, screenY = 600f, width = 300, height = 96),
        )
    }
}
