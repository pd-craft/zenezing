// File groups the bank picker composables with their BankChoice item type.
@file:Suppress("MatchingDeclarationName")

package com.dpcraft.zenezing.ui.instrument

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.dpcraft.zenezing.domain.bank.BANK_ELECTRO_FLUTE
import com.dpcraft.zenezing.domain.bank.BANK_SAPE
import com.dpcraft.zenezing.domain.bank.BankId
import com.dpcraft.zenezing.domain.bank.FIRST_BANK
import com.dpcraft.zenezing.ui.components.RadioList
import com.dpcraft.zenezing.ui.markers.UiLog
import com.dpcraft.zenezing.ui.markers.rememberUiLineWriter
import com.dpcraft.zenezing.ui.markers.uiTarget
import com.dpcraft.zenezing.ui.resources.Res
import com.dpcraft.zenezing.ui.resources.bank_electro_flute
import com.dpcraft.zenezing.ui.resources.bank_mid_handpan
import com.dpcraft.zenezing.ui.resources.bank_sape
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

/** A bank the picker offers: its manifest id and its name. */
class BankChoice(val id: BankId, val name: StringResource)

/** The banks in picker order; ids are the sample manifest's bank keys until presets list banks. */
val BANK_CHOICES =
    listOf(
        BankChoice(FIRST_BANK, Res.string.bank_mid_handpan),
        BankChoice(BANK_SAPE, Res.string.bank_sape),
        BankChoice(BANK_ELECTRO_FLUTE, Res.string.bank_electro_flute),
    )

/** The name of the bank [current] as the picker shows it; null when no bank is chosen. */
@Composable
fun bankName(current: BankId?): String? = BANK_CHOICES.firstOrNull { it.id == current }?.let { stringResource(it.name) }

/** The open bank list: one row per bank, the [current] one chosen; a tap on a row calls [onPick] with its id. */
@Suppress("LongParameterList") // Flat component parameters avoid a wrapper allocation; shown is the A6 headroom preview hook.
@Composable
fun BankPickerMenu(
    banks: List<BankChoice>,
    current: BankId?,
    onPick: (BankId) -> Unit,
    uiLog: UiLog?,
    modifier: Modifier = Modifier,
    shown: (String) -> String = { it },
) {
    val line = rememberUiLineWriter(uiLog)
    RadioList(
        items = banks.map { shown(stringResource(it.name)) },
        selected = banks.indexOfFirst { it.id == current },
        onSelect = { onPick(banks[it].id) },
        modifier = modifier,
        itemModifier = { Modifier.uiTarget(line, "bankRow.${banks[it].id.value}") },
        dataNames = true,
    )
}
