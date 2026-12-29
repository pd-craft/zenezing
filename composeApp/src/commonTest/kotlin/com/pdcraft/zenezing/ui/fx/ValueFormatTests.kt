package com.pdcraft.zenezing.ui.fx

import com.pdcraft.zenezing.domain.catalogue.ParameterCatalogue
import com.pdcraft.zenezing.domain.catalogue.ParameterRow
import com.pdcraft.zenezing.domain.catalogue.ParameterUnit
import kotlin.test.Test
import kotlin.test.assertEquals

/** The glyphs of the shipped strings (common_decimal_separator, common_minus_sign, common_plus_sign). */
internal val TEST_GLYPHS = NumberGlyphs(decimalSeparator = ".", minus = "−", plus = "+")

@Suppress("FunctionName")
class ValueFormatTests {
    private val rows = ParameterCatalogue.rows

    private fun row(key: String): ParameterRow = rows[ParameterCatalogue.idOf(rows, key).index]

    private fun shown(key: String, value: Float): ShownValue = shownValue(row(key), value, TEST_GLYPHS)

    @Test
    fun Format_GridDecimalsFollowStepsPerUnit() {
        assertEquals(0, gridDecimals(ParameterUnit.Ms))
        assertEquals(1, gridDecimals(ParameterUnit.Seconds))
        assertEquals(0, gridDecimals(ParameterUnit.Percent))
        assertEquals(1, gridDecimals(ParameterUnit.Db))
    }

    @Test
    fun Format_Ms() {
        assertEquals(ShownValue.Number("500", ShownUnit.Ms), shown("delay.time", 500f))
        assertEquals(ShownValue.Number("1", ShownUnit.Ms), shown("compressor.attack", 1f))
        assertEquals(ShownValue.Number("12", ShownUnit.Ms), shown("compressor.attack", 12.4f))
        assertEquals(ShownValue.Number("13", ShownUnit.Ms), shown("compressor.attack", 12.5f))
    }

    @Test
    fun Format_Seconds() {
        assertEquals(ShownValue.Number("2.0", ShownUnit.Seconds), shown("reverb.decay", 2f))
        assertEquals(ShownValue.Number("0.2", ShownUnit.Seconds), shown("reverb.decay", 0.2f))
        assertEquals(ShownValue.Number("30.0", ShownUnit.Seconds), shown("reverb.decay", 29.96f))
    }

    @Test
    fun Format_HzAndKhzBands() {
        assertEquals(ShownValue.Number("0.80", ShownUnit.Hz), shown("chorus.rate", 0.8f))
        assertEquals(ShownValue.Number("5.00", ShownUnit.Hz), shown("chorus.rate", 5f))
        assertEquals(ShownValue.Number("10", ShownUnit.Hz), shown("filter.cutoff", 9.996f))
        assertEquals(ShownValue.Number("400", ShownUnit.Hz), shown("filter.cutoff", 400f))
        assertEquals(ShownValue.Number("999", ShownUnit.Hz), shown("filter.cutoff", 999.4f))
        assertEquals(ShownValue.Number("1.00", ShownUnit.KHz), shown("filter.cutoff", 999.6f))
        assertEquals(ShownValue.Number("2.00", ShownUnit.KHz), shown("filter.cutoff", 2000f))
        assertEquals(ShownValue.Number("10.0", ShownUnit.KHz), shown("filter.cutoff", 9996f))
        assertEquals(ShownValue.Number("22.0", ShownUnit.KHz), shown("filter.cutoff", 22000f))
    }

    // The Input Volume's ends: whole dB, signed like every dB value.
    @Test
    fun Format_WholeDb() {
        assertEquals(ShownValue.Number("−32", ShownUnit.Db), wholeDb(-32, TEST_GLYPHS))
        assertEquals(ShownValue.Number("+3", ShownUnit.Db), wholeDb(3, TEST_GLYPHS))
        assertEquals(ShownValue.Number("0", ShownUnit.Db), wholeDb(0, TEST_GLYPHS))
    }

    @Test
    fun Format_SignedWholeOmitsSignAtZero() {
        assertEquals("0", signedWhole(0, TEST_GLYPHS))
        assertEquals("+12", signedWhole(12, TEST_GLYPHS))
        assertEquals("−50", signedWhole(-50, TEST_GLYPHS))
    }

    @Test
    fun Format_PercentOfShareHalvesUpAndClamps() {
        assertEquals("0", percentText(0f))
        assertEquals("50", percentText(0.5f))
        assertEquals("13", percentText(0.125f))
        assertEquals("99", percentText(0.994f))
        assertEquals("100", percentText(0.995f))
        assertEquals("0", percentText(-0.2f))
        assertEquals("100", percentText(1.2f))
    }

    @Test
    fun Format_DbSignedAndLocaleFree() {
        assertEquals(ShownValue.Number("+6.0", ShownUnit.Db), shown("eq.out.treble", 6f))
        assertEquals(ShownValue.Number("−12.0", ShownUnit.Db), shown("eq.out.treble", -12f))
        assertEquals(ShownValue.Number("0.0", ShownUnit.Db), shown("eq.out.treble", 0f))
        assertEquals(ShownValue.Number("0.0", ShownUnit.Db), shown("eq.out.treble", -0.04f))
        assertEquals(ShownValue.Number("−70.0", ShownUnit.Db), shown("master.volume", -70f))
        assertEquals(ShownValue.Number("+2.5", ShownUnit.Db), shown("master.volume", 2.45f))
    }

    @Test
    fun Format_GlyphsComeFromTheCaller() {
        val glyphs = NumberGlyphs(decimalSeparator = ",", minus = "-", plus = "p")
        assertEquals(ShownValue.Number("-12,0", ShownUnit.Db), shownValue(row("eq.out.treble"), -12f, glyphs))
        assertEquals(ShownValue.Number("p6,0", ShownUnit.Db), shownValue(row("eq.out.treble"), 6f, glyphs))
        assertEquals(ShownValue.Number("2,97", ShownUnit.KHz), shownValue(row("filter.cutoff"), 2970f, glyphs))
    }

    @Test
    fun Format_Percent() {
        assertEquals(ShownValue.Number("30", ShownUnit.Percent), shown("delay.mix", 30f))
        assertEquals(ShownValue.Number("0", ShownUnit.Percent), shown("delay.mix", 0.4f))
        assertEquals(ShownValue.Number("95", ShownUnit.Percent), shown("delay.feedback", 95f))
    }

    @Test
    fun Format_ChoiceShowsItsOptionKey() {
        assertEquals(ShownValue.Option("ping_pong"), shown("delay.mode", 1f))
        assertEquals(ShownValue.Option("minus_6_db"), shown("output.limiter", 3f))
        assertEquals(ShownValue.Option("on"), shown("reverb.freeze", 1f))
    }
}
