package com.pdcraft.zenezing.ui.fx

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.pdcraft.zenezing.domain.catalogue.EffectChip
import com.pdcraft.zenezing.domain.catalogue.FxCardId
import com.pdcraft.zenezing.domain.catalogue.ParameterId
import com.pdcraft.zenezing.domain.catalogue.ParameterRow
import com.pdcraft.zenezing.domain.pitch.PitchState
import com.pdcraft.zenezing.services.state.api.Action
import com.pdcraft.zenezing.services.state.api.ActionSource
import com.pdcraft.zenezing.services.state.api.FxCardState
import com.pdcraft.zenezing.services.state.api.SetFxTabVisible
import com.pdcraft.zenezing.ui.components.CardShell
import com.pdcraft.zenezing.ui.components.Divider
import com.pdcraft.zenezing.ui.components.NavRow
import com.pdcraft.zenezing.ui.markers.UiLog
import com.pdcraft.zenezing.ui.markers.rememberUiLineWriter
import com.pdcraft.zenezing.ui.markers.uiTarget
import com.pdcraft.zenezing.ui.resources.Res
import com.pdcraft.zenezing.ui.resources.fx_collapse_card_desc
import com.pdcraft.zenezing.ui.resources.fx_expand_card_desc
import com.pdcraft.zenezing.ui.resources.fx_gestures_title
import com.pdcraft.zenezing.ui.resources.fx_live_state
import com.pdcraft.zenezing.ui.resources.fx_shape_title
import com.pdcraft.zenezing.ui.resources.fx_tab_hidden_desc
import com.pdcraft.zenezing.ui.resources.fx_tab_visible_desc
import org.jetbrains.compose.resources.stringResource

/**
 * The Pro view: the head items (the Instrument row, the Shape and Gestures sections; [headBody] draws a section's body), then every card
 * in a list, one open at a time; each item has the Visible eye.
 */
// The head items and every card's list item; headBody draws a different item's body at each call, so no slot state moves.
@Suppress("LongParameterList", "LongMethod", "ContentSlotReused")
@Composable
internal fun ProRoot(
    cards: List<FxCardState>,
    expandedCard: FxCardId?,
    onToggleExpand: (FxCardId) -> Unit,
    headBody: @Composable (FxCardId, CardColumns) -> Unit,
    currentBankName: String?,
    onOpenInstrument: () -> Unit,
    rows: List<ParameterRow>,
    valueOf: (ParameterId) -> Float,
    outputOf: (ParameterId) -> Float,
    soundingOf: (FxCardId) -> Boolean,
    pitch: PitchState,
    dispatch: (Action) -> Unit,
    onApplyChip: (EffectChip) -> Unit,
    glyphs: NumberGlyphs,
    shown: (String) -> String,
    uiLog: UiLog?,
) {
    val listCards = remember(cards) { cards.filterNot { it.id in FxCardId.HEAD_ITEMS } }
    val headOf: (FxCardId) -> FxCardState = { id -> cards.first { it.id == id } }
    val listState = rememberLazyListState()
    LaunchedEffect(expandedCard) {
        val target = expandedCard ?: return@LaunchedEffect
        val index = listCards.indexOfFirst { it.id == target }
        // The head items come first.
        if (index >= 0) listState.animateScrollToItem(index + FxCardId.HEAD_ITEMS.size)
    }
    var gesturesOpen by remember { mutableStateOf(false) }
    var shapeOpen by remember { mutableStateOf(false) }
    val liveState = shown(stringResource(Res.string.fx_live_state))

    LazyColumn(state = listState, modifier = Modifier.fillMaxSize()) {
        item(key = FxCardId.Instrument.key) {
            Column(Modifier.fillMaxWidth()) {
                InstrumentRow(
                    currentBankName = currentBankName,
                    onOpenInstrument = onOpenInstrument,
                    shown = shown,
                    uiLog = uiLog,
                )
                Divider()
            }
        }
        item(key = FxCardId.Shape.key) {
            val head = headOf(FxCardId.Shape)
            val title = shown(stringResource(Res.string.fx_shape_title))
            Column(Modifier.fillMaxWidth()) {
                CardShell(
                    title = title,
                    sounding = false,
                    soundingDescription = liveState,
                    visible = head.visible,
                    visibleDescription = visibleDescription(head, title),
                    onToggleVisible = toggleVisible(head, dispatch),
                    expanded = shapeOpen,
                    expandDescription =
                        stringResource(if (shapeOpen) Res.string.fx_collapse_card_desc else Res.string.fx_expand_card_desc, title),
                    onToggleExpand = { shapeOpen = !shapeOpen },
                ) {
                    headBody(FxCardId.Shape, CardColumns.One)
                }
                Divider()
            }
        }
        item(key = FxCardId.Gestures.key) {
            val head = headOf(FxCardId.Gestures)
            val title = shown(stringResource(Res.string.fx_gestures_title))
            Column(Modifier.fillMaxWidth()) {
                CardShell(
                    title = title,
                    sounding = false,
                    soundingDescription = liveState,
                    visible = head.visible,
                    visibleDescription = visibleDescription(head, title),
                    onToggleVisible = toggleVisible(head, dispatch),
                    expanded = gesturesOpen,
                    expandDescription =
                        stringResource(if (gesturesOpen) Res.string.fx_collapse_card_desc else Res.string.fx_expand_card_desc, title),
                    onToggleExpand = { gesturesOpen = !gesturesOpen },
                ) {
                    headBody(FxCardId.Gestures, CardColumns.One)
                }
                Divider()
            }
        }
        itemsIndexed(listCards, key = { _, card -> card.id.key }) { _, card ->
            val title = shown(keyedText(cardTitleKey(card.id)))
            val isExpanded = expandedCard == card.id
            val expDesc =
                stringResource(
                    if (isExpanded) Res.string.fx_collapse_card_desc else Res.string.fx_expand_card_desc,
                    title,
                )
            Column(Modifier.fillMaxWidth()) {
                CardShell(
                    title = title,
                    sounding = rememberSounding(card.id, soundingOf),
                    soundingDescription = liveState,
                    on = card.on,
                    onToggleOn = onToggleOnOf(card, dispatch),
                    visible = card.visible,
                    visibleDescription = visibleDescription(card, title),
                    onToggleVisible = toggleVisible(card, dispatch),
                    expanded = isExpanded,
                    expandDescription = expDesc,
                    onToggleExpand = { onToggleExpand(card.id) },
                ) {
                    FxCardBody(
                        model = rememberCardBody(card, dispatch),
                        rows = rows,
                        valueOf = valueOf,
                        outputOf = outputOf,
                        pitch = pitch,
                        onApplyChip = onApplyChip,
                        glyphs = glyphs,
                        shown = shown,
                        uiLog = uiLog,
                        columns = CardColumns.One,
                    )
                }
                Divider()
            }
        }
    }
}

/** The Instrument row: the playing bank's name; a tap opens the bank list. No Visible eye: it is never a Quick tab. */
@Composable
private fun InstrumentRow(
    currentBankName: String?,
    onOpenInstrument: () -> Unit,
    shown: (String) -> String,
    uiLog: UiLog?,
) {
    NavRow(
        label = shown(keyedText(cardTitleKey(FxCardId.Instrument))),
        onClick = onOpenInstrument,
        modifier = Modifier.uiTarget(rememberUiLineWriter(uiLog), "instrumentRow"),
        caption = currentBankName?.let(shown),
        chevronDown = true,
    )
}

@Composable
private fun visibleDescription(item: FxCardState, title: String): String =
    stringResource(if (item.visible) Res.string.fx_tab_visible_desc else Res.string.fx_tab_hidden_desc, title)

private fun toggleVisible(item: FxCardState, dispatch: (Action) -> Unit): () -> Unit =
    { dispatch(SetFxTabVisible(item.id, !item.visible, ActionSource.User)) }
