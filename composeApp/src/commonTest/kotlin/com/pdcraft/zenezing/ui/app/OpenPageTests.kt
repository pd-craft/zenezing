package com.pdcraft.zenezing.ui.app

import com.pdcraft.zenezing.services.state.api.Layer
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

@Suppress("FunctionName")
class OpenPageTests {
    @Test
    fun NoPage_WithoutALayerOrUnderPopUpsOnly() {
        assertNull(openPage(emptyList()))
        assertNull(openPage(listOf(Layer.BankPicker, Layer.PadLayoutPicker)))
    }

    @Test
    fun OnePage_IsShown() {
        for (page in listOf(Layer.Settings, Layer.About, Layer.Help)) assertEquals(page, openPage(listOf(page)))
    }

    @Test
    fun PageOverSettings_IsShown_AndSettingsOnceItCloses() {
        for (page in listOf(Layer.About, Layer.Help)) {
            val layers = listOf(Layer.Settings, page)
            assertEquals(page, openPage(layers))
            assertEquals(Layer.Settings, openPage(layers.dropLast(1)))
        }
    }

    @Test
    fun PopUpOnTopOrBetween_LeavesThePage() {
        for (popUp in listOf(Layer.BankPicker, Layer.PadLayoutPicker)) {
            assertEquals(Layer.Settings, openPage(listOf(Layer.Settings, popUp)))
            assertEquals(Layer.Help, openPage(listOf(Layer.Settings, Layer.Help, popUp)))
            assertEquals(Layer.Help, openPage(listOf(Layer.Settings, popUp, Layer.Help)))
        }
    }
}
