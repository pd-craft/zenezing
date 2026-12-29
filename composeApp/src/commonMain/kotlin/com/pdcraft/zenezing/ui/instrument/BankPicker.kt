// File groups the bank picker composables with their BankChoice item type.
@file:Suppress("MatchingDeclarationName")

package com.pdcraft.zenezing.ui.instrument

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.IntOffset
import com.pdcraft.zenezing.domain.bank.BANK_CELLO
import com.pdcraft.zenezing.domain.bank.BANK_DAN_TRANH
import com.pdcraft.zenezing.domain.bank.BANK_HAND_CHIMES
import com.pdcraft.zenezing.domain.bank.BANK_HARMONICA
import com.pdcraft.zenezing.domain.bank.BANK_KIT_BELLS
import com.pdcraft.zenezing.domain.bank.BANK_KIT_FUN
import com.pdcraft.zenezing.domain.bank.BANK_PIANO
import com.pdcraft.zenezing.domain.bank.BANK_RECORDER
import com.pdcraft.zenezing.domain.bank.BANK_SAXELLO
import com.pdcraft.zenezing.domain.bank.BANK_STRUMSTICK
import com.pdcraft.zenezing.domain.bank.BANK_TROMBONE
import com.pdcraft.zenezing.domain.bank.BANK_TUBULAR_BELLS
import com.pdcraft.zenezing.domain.bank.BANK_TUBULAR_GLOCKENSPIEL
import com.pdcraft.zenezing.domain.bank.BANK_XYLOPHONE
import com.pdcraft.zenezing.domain.bank.BankId
import com.pdcraft.zenezing.ui.components.AnchoredPopover
import com.pdcraft.zenezing.ui.components.RadioList
import com.pdcraft.zenezing.ui.markers.UiLog
import com.pdcraft.zenezing.ui.markers.rememberUiLineWriter
import com.pdcraft.zenezing.ui.markers.uiTarget
import com.pdcraft.zenezing.ui.resources.Res
import com.pdcraft.zenezing.ui.resources.bank_cello
import com.pdcraft.zenezing.ui.resources.bank_dan_tranh
import com.pdcraft.zenezing.ui.resources.bank_hand_chimes
import com.pdcraft.zenezing.ui.resources.bank_harmonica
import com.pdcraft.zenezing.ui.resources.bank_kit_bells
import com.pdcraft.zenezing.ui.resources.bank_kit_fun
import com.pdcraft.zenezing.ui.resources.bank_piano
import com.pdcraft.zenezing.ui.resources.bank_recorder
import com.pdcraft.zenezing.ui.resources.bank_saxello
import com.pdcraft.zenezing.ui.resources.bank_strumstick
import com.pdcraft.zenezing.ui.resources.bank_trombone
import com.pdcraft.zenezing.ui.resources.bank_tubular_bells
import com.pdcraft.zenezing.ui.resources.bank_tubular_glockenspiel
import com.pdcraft.zenezing.ui.resources.bank_xylophone
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

/** A bank the picker offers: its manifest id and its name. */
internal class BankChoice(val id: BankId, val name: StringResource)

/** The banks in picker order; ids are the sample manifest's bank keys. */
internal val BANK_CHOICES =
    listOf(
        BankChoice(BANK_PIANO, Res.string.bank_piano),
        BankChoice(BANK_XYLOPHONE, Res.string.bank_xylophone),
        BankChoice(BANK_TUBULAR_BELLS, Res.string.bank_tubular_bells),
        BankChoice(BANK_HAND_CHIMES, Res.string.bank_hand_chimes),
        BankChoice(BANK_TUBULAR_GLOCKENSPIEL, Res.string.bank_tubular_glockenspiel),
        BankChoice(BANK_KIT_BELLS, Res.string.bank_kit_bells),
        BankChoice(BANK_RECORDER, Res.string.bank_recorder),
        BankChoice(BANK_HARMONICA, Res.string.bank_harmonica),
        BankChoice(BANK_SAXELLO, Res.string.bank_saxello),
        BankChoice(BANK_DAN_TRANH, Res.string.bank_dan_tranh),
        BankChoice(BANK_STRUMSTICK, Res.string.bank_strumstick),
        BankChoice(BANK_CELLO, Res.string.bank_cello),
        BankChoice(BANK_TROMBONE, Res.string.bank_trombone),
        BankChoice(BANK_KIT_FUN, Res.string.bank_kit_fun),
    )

/** The name of the bank [current] as the picker shows it; null when no bank is chosen. */
@Composable
internal fun bankName(current: BankId?): String? = BANK_CHOICES.firstOrNull { it.id == current }?.let { stringResource(it.name) }

/** The open bank list: one row per bank, the [current] one chosen; a tap on a row calls [onPick] with its id. */
@Suppress("LongParameterList") // Flat component parameters avoid a wrapper allocation; shown is the headroom preview hook.
@Composable
internal fun BankPickerMenu(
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

/** Scrim and dropdown list for the open bank picker; outside tap calls [onDismiss] and consumes the touch so no pad plays under it. */
@Suppress("LongParameterList") // Overlay slot parameters passed from the app shell.
@Composable
internal fun BankPickerOverlay(
    currentBank: BankId?,
    anchorOffset: IntOffset,
    onPick: (BankId) -> Unit,
    onDismiss: () -> Unit,
    uiLog: UiLog?,
    modifier: Modifier = Modifier,
    shown: (String) -> String = { it },
) {
    AnchoredPopover(anchorOffset, onDismiss, modifier) {
        BankPickerMenu(banks = BANK_CHOICES, current = currentBank, onPick = onPick, uiLog = uiLog, shown = shown)
    }
}
