package com.pdcraft.zenezing.ui.fx

import com.pdcraft.zenezing.domain.catalogue.ParameterRow
import com.pdcraft.zenezing.domain.catalogue.ParameterUnit
import com.pdcraft.zenezing.domain.catalogue.clamp
import com.pdcraft.zenezing.domain.catalogue.isOffAtMax
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.log10
import kotlin.math.round
import kotlin.math.roundToInt

// Decimals per unit, an owner decision. ms, s, % and dB show the value grid of their ParameterUnit.stepsPerUnit (1 step per unit:
// no decimals; 10: one), so a value never shows as its top step unless isOffAtMax reads it as Off. Hz shows three digits or more by size,
// in bands that change at 10: below 10 Hz two decimals, then whole Hz; from 1000 Hz in kHz, below 10 kHz two decimals, then one.

/** Decimals of a Hz value below [BAND_LIMIT] Hz (Chorus Rate 0.10–5.00 Hz). */
private const val SMALL_HZ_DECIMALS = 2

/** Decimals of a Hz value from [BAND_LIMIT] Hz up to 1 kHz. */
private const val HZ_DECIMALS = 0

/** Decimals of a kHz value below [BAND_LIMIT] kHz. */
private const val SMALL_KHZ_DECIMALS = 2

/** Decimals of a kHz value from [BAND_LIMIT] kHz. */
private const val KHZ_DECIMALS = 1

/** Where the Hz and kHz bands change, in their unit. */
private const val BAND_LIMIT = 10f

/** dB values above 0 carry a plus sign (a boost against a cut). */
private const val DB_SIGNED = true

private const val HZ_PER_KHZ = 1000f

/** A share of 1 is 100 percent: the unit's meaning, not an effect's macro strength scale. */
private const val PERCENT_PER_SHARE = 100f

private const val HALF = 0.5
private const val TEN = 10L

/** The unit a number is shown in; the UI maps each to its `%1$s …` string resource. */
internal enum class ShownUnit { Ms, Seconds, Hz, KHz, Db, Percent }

/** The glyphs of a shown number, from the string resources; locale-free (as in DAWs), so never the device's. */
internal data class NumberGlyphs(val decimalSeparator: String, val minus: String, val plus: String)

/** A row value as the UI shows it, before the words and symbols from resources. */
internal sealed interface ShownValue {
    /** [text] is the number with its decimals and sign, no unit. */
    data class Number(val text: String, val unit: ShownUnit) : ShownValue

    /** A Choice row's option key. */
    data class Option(val key: String) : ShownValue

    /** An Off-at-max row at its top step. */
    data object Off : ShownValue
}

/** [value] of [row] as shown: Off at an Off-at-max row's top step, a Choice row's option, else the number in its unit, in [glyphs]. */
internal fun shownValue(row: ParameterRow, value: Float, glyphs: NumberGlyphs): ShownValue {
    if (row.isOffAtMax(value)) return ShownValue.Off
    return when (row.unit) {
        ParameterUnit.Hz -> hertz(value, glyphs)
        ParameterUnit.Ms -> ShownValue.Number(fixed(value, gridDecimals(row.unit), plus = false, glyphs), ShownUnit.Ms)
        ParameterUnit.Seconds -> ShownValue.Number(fixed(value, gridDecimals(row.unit), plus = false, glyphs), ShownUnit.Seconds)
        ParameterUnit.Percent -> ShownValue.Number(fixed(value, gridDecimals(row.unit), plus = false, glyphs), ShownUnit.Percent)
        ParameterUnit.Db -> ShownValue.Number(fixed(value, gridDecimals(row.unit), plus = DB_SIGNED, glyphs), ShownUnit.Db)
        ParameterUnit.Choice -> ShownValue.Option(row.choices[row.clamp(value).toInt()].wireKey)
    }
}

/** [value] as a whole number with [glyphs]' plus above 0 and minus below 0; no sign at 0. */
internal fun signedWhole(value: Int, glyphs: NumberGlyphs): String = fixed(value.toFloat(), decimals = 0, plus = true, glyphs)

/** [db] whole decibels as shown, signed like every dB value: the Input Volume's ends, which it sets in whole dB. */
internal fun wholeDb(db: Int, glyphs: NumberGlyphs): ShownValue.Number =
    ShownValue.Number(signedWhole(db, glyphs), ShownUnit.Db)

/** [share] 0–1 as whole percent 0–100, halves up; a share outside 0–1 is clamped first. */
internal fun percentText(share: Float): String = (share.coerceIn(0f, 1f) * PERCENT_PER_SHARE).roundToInt().toString()

/** Decimals that show one step of [unit]'s display grid. */
internal fun gridDecimals(unit: ParameterUnit): Int = round(log10(unit.stepsPerUnit)).toInt()

private fun hzToKhz(hz: Float): Float = hz / HZ_PER_KHZ

private fun hertz(hz: Float, glyphs: NumberGlyphs): ShownValue.Number {
    // A band ends where its rounding would show the next band's first value (9.996 Hz is 10 Hz, not 10.00 Hz).
    return if (hz < roundsTo(HZ_PER_KHZ, HZ_DECIMALS)) {
        val decimals = if (hz < roundsTo(BAND_LIMIT, SMALL_HZ_DECIMALS)) SMALL_HZ_DECIMALS else HZ_DECIMALS
        ShownValue.Number(fixed(hz, decimals, plus = false, glyphs), ShownUnit.Hz)
    } else {
        val khz = hzToKhz(hz)
        val decimals = if (khz < roundsTo(BAND_LIMIT, SMALL_KHZ_DECIMALS)) SMALL_KHZ_DECIMALS else KHZ_DECIMALS
        ShownValue.Number(fixed(khz, decimals, plus = false, glyphs), ShownUnit.KHz)
    }
}

/** The smallest value that shows as [limit] at [decimals]: [limit] less half a step. */
private fun roundsTo(limit: Float, decimals: Int): Float = (limit - HALF / pow10(decimals)).toFloat()

/** [value] with [decimals] decimals, halves away from zero; a sign only when the shown number is not zero. */
private fun fixed(value: Float, decimals: Int, plus: Boolean, glyphs: NumberGlyphs): String {
    val scale = pow10(decimals)
    val scaled = floor(abs(value.toDouble()) * scale + HALF).toLong()
    val sign =
        when {
            scaled == 0L -> ""
            value < 0f -> glyphs.minus
            plus -> glyphs.plus
            else -> ""
        }
    val whole = scaled / scale
    if (decimals == 0) return "$sign$whole"
    return "$sign$whole${glyphs.decimalSeparator}${(scaled % scale).toString().padStart(decimals, '0')}"
}

private fun pow10(decimals: Int): Long {
    var scale = 1L
    repeat(decimals) { scale *= TEN }
    return scale
}
