package com.pdcraft.zenezing.ui.fx

import com.pdcraft.zenezing.domain.catalogue.Effect
import com.pdcraft.zenezing.domain.catalogue.FxCardId
import com.pdcraft.zenezing.domain.catalogue.ParameterCatalogue
import com.pdcraft.zenezing.domain.gesture.GestureDirection
import com.pdcraft.zenezing.domain.gesture.Macro
import com.pdcraft.zenezing.ui.resources.Res
import com.pdcraft.zenezing.ui.resources.allStringResources
import com.pdcraft.zenezing.ui.theme.atHeadroom
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@Suppress("FunctionName")
class FxTextsTests {
    @Test
    fun Texts_KeysFollowTheResourceNames() {
        assertEquals("param_eq_in_bass_label", labelKey(ParameterCatalogue.rows.first { it.key == "eq.in.bass" }))
        assertEquals("fx_lo_fi_title", titleKey(Effect.LoFi))
        assertEquals("fx_input_eq_title", titleKey(Effect.InputEq))
        assertEquals("fx_output_eq_title", titleKey(Effect.OutputEq))
        assertEquals("fx_instrument_label", cardTitleKey(FxCardId.Instrument))
        assertEquals("fx_shape_title", cardTitleKey(FxCardId.Shape))
        assertEquals("common_off", optionKey("off"))
        assertEquals("option_ping_pong", optionKey("ping_pong"))
    }

    @Test
    fun Texts_EveryRowEffectAndOptionHasItsString() {
        val missing = ArrayList<String>()
        val keys = ArrayList<String>()
        for (row in ParameterCatalogue.rows) {
            keys.add(labelKey(row))
            for (option in row.choices) keys.add(optionKey(option.wireKey))
        }
        for (card in FxCardId.entries) {
            keys.add(cardTitleKey(card))
            // A head item's body has no hint line.
            if (card !in FxCardId.HEAD_ITEMS) keys.add(cardHintKey(card))
        }
        for (chip in ParameterCatalogue.chips) {
            keys.add(chipKey(chip.key))
        }
        for (macro in Macro.entries) keys.add(macroKey(macro))
        for (direction in GestureDirection.entries) keys.add(directionKey(direction))
        for (key in keys) if (key !in Res.allStringResources) missing.add(key)
        assertTrue(missing.isEmpty(), missing.toString())
    }

    @Test
    fun Headroom_FortyPercentLongerFromItsOwnCharacters() {
        assertEquals("MixMi", atHeadroom("Mix"))
        assertEquals(14, atHeadroom("Compressor").length)
        assertEquals("", atHeadroom(""))
    }
}
