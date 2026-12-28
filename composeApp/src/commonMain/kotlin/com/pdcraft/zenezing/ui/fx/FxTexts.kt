package com.pdcraft.zenezing.ui.fx

import androidx.compose.runtime.Composable
import com.pdcraft.zenezing.domain.catalogue.Effect
import com.pdcraft.zenezing.domain.catalogue.FxCardId
import com.pdcraft.zenezing.domain.catalogue.NoEffect
import com.pdcraft.zenezing.domain.catalogue.ParameterRow
import com.pdcraft.zenezing.ui.resources.Res
import com.pdcraft.zenezing.ui.resources.allStringResources
import com.pdcraft.zenezing.ui.resources.common_decimal_separator
import com.pdcraft.zenezing.ui.resources.common_minus_sign
import com.pdcraft.zenezing.ui.resources.common_off
import com.pdcraft.zenezing.ui.resources.common_plus_sign
import com.pdcraft.zenezing.ui.resources.common_unit_db
import com.pdcraft.zenezing.ui.resources.common_unit_hz
import com.pdcraft.zenezing.ui.resources.common_unit_khz
import com.pdcraft.zenezing.ui.resources.common_unit_ms
import com.pdcraft.zenezing.ui.resources.common_unit_percent
import com.pdcraft.zenezing.ui.resources.common_unit_s
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

// Catalogue keys map to resource keys by name (param_<row key>_label, fx_<effect>_title, option_<option key>);
// FxTextsTests checks that every production row, effect and option has its string.

/** Resource key of [row]'s label: `delay.time` → `param_delay_time_label`. */
internal fun labelKey(row: ParameterRow): String = "param_${row.key.replace('.', '_')}_label"

/** Resource key of [effect]'s title: `LoFi` → `fx_lo_fi_title`. */
internal fun titleKey(effect: Effect): String {
    val name = StringBuilder()
    for (index in effect.name.indices) {
        val ch = effect.name[index]
        if (index > 0 && ch.isUpperCase()) name.append('_')
        name.append(ch.lowercaseChar())
    }
    return "fx_${name}_title"
}

/** Resource key of [card]'s title: `FxCardId.LoFi` → `fx_lo_fi_title`, `FxCardId.Pitch` → `fx_pitch_title`. */
internal fun cardTitleKey(card: FxCardId): String =
    when (val effect = card.effect) {
        is Effect -> titleKey(effect)
        // The Instrument row's own label, also its Quick tab's title.
        NoEffect -> if (card == FxCardId.Instrument) "fx_instrument_label" else "fx_${card.key}_title"
    }

/** Resource key of [card]'s one-line card hint: `FxCardId.Delay` → `fx_delay_hint`. */
internal fun cardHintKey(card: FxCardId): String =
    if (card == FxCardId.LoFi) "fx_lo_fi_hint" else "fx_${card.key}_hint"

/** Resource key of an [com.pdcraft.zenezing.domain.catalogue.EffectChip]: `"room"` → `"chip_room"`. */
internal fun chipKey(key: String): String = "chip_$key"

/** Resource key of a Choice option: the `off` and `on` options use the shared words. */
internal fun optionKey(option: String): String =
    when (option) {
        OPTION_OFF -> "common_off"
        OPTION_ON -> "common_on"
        else -> "option_$option"
    }

private const val OPTION_OFF = "off"
private const val OPTION_ON = "on"

/** The string of resource [key]; a missing key is a programmer error (the test covers every catalogue key). */
@Composable
internal fun keyedText(key: String): String =
    stringResource(checkNotNull(Res.allStringResources[key]) { "ZENEZING UI: no string resource $key" })

/** [value] with its unit, option word or Off, from the resources. */
@Composable
internal fun shownText(value: ShownValue): String =
    when (value) {
        is ShownValue.Number -> stringResource(unitResource(value.unit), value.text)
        is ShownValue.Option -> keyedText(optionKey(value.key))
        ShownValue.Off -> stringResource(Res.string.common_off)
    }

/** The glyphs [shownValue] builds numbers with, from the resources. */
@Composable
internal fun numberGlyphs(): NumberGlyphs =
    NumberGlyphs(
        decimalSeparator = stringResource(Res.string.common_decimal_separator),
        minus = stringResource(Res.string.common_minus_sign),
        plus = stringResource(Res.string.common_plus_sign),
    )

private fun unitResource(unit: ShownUnit): StringResource =
    when (unit) {
        ShownUnit.Ms -> Res.string.common_unit_ms
        ShownUnit.Seconds -> Res.string.common_unit_s
        ShownUnit.Hz -> Res.string.common_unit_hz
        ShownUnit.KHz -> Res.string.common_unit_khz
        ShownUnit.Db -> Res.string.common_unit_db
        ShownUnit.Percent -> Res.string.common_unit_percent
    }
