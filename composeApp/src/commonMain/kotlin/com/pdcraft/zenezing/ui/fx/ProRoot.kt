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
import com.pdcraft.zenezing.domain.catalogue.Effect
import com.pdcraft.zenezing.domain.catalogue.EffectChip
import com.pdcraft.zenezing.domain.catalogue.FxCardId
import com.pdcraft.zenezing.domain.catalogue.MacroStrengths
import com.pdcraft.zenezing.domain.catalogue.ParameterId
import com.pdcraft.zenezing.domain.catalogue.ParameterRow
import com.pdcraft.zenezing.domain.gesture.GestureDirection
import com.pdcraft.zenezing.domain.gesture.GestureSlot
import com.pdcraft.zenezing.domain.gesture.GestureSlots
import com.pdcraft.zenezing.domain.gesture.MacroPositions
import com.pdcraft.zenezing.domain.pitch.PitchState
import com.pdcraft.zenezing.services.state.api.Action
import com.pdcraft.zenezing.services.state.api.ActionSource
import com.pdcraft.zenezing.services.state.api.FxCardState
import com.pdcraft.zenezing.services.state.api.SetFxTabVisible
import com.pdcraft.zenezing.services.state.api.SetMacro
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
import com.pdcraft.zenezing.ui.resources.fx_instrument_label
import com.pdcraft.zenezing.ui.resources.fx_live_state
import com.pdcraft.zenezing.ui.resources.fx_shape_title
import com.pdcraft.zenezing.ui.resources.fx_tab_hidden_desc
import com.pdcraft.zenezing.ui.resources.fx_tab_visible_desc
import org.jetbrains.compose.resources.stringResource

// The head items before the cards: the Instrument row, the Shape section and the Gestures section.
private const val PRO_HEAD_ITEMS = 3
private const val INSTRUMENT_ITEM_KEY = "instrument"
private const val SHAPE_ITEM_KEY = "shape"
private const val GESTURES_ITEM_KEY = "gestures"

/** The Pro view: the Instrument row, the Shape and Gestures sections, then every card in a list, one open at a time. */
@Suppress("LongParameterList", "LongMethod") // The head items and every card's list item.
@Composable
internal fun ProRoot(
    cards: List<FxCardState>,
    expandedCard: FxCardId?,
    onToggleExpand: (FxCardId) -> Unit,
    gestureSlots: GestureSlots,
    onSetGestureSlot: (GestureDirection, GestureSlot) -> Unit,
    macroStrengths: MacroStrengths,
    onSetMacroStrength: (Effect, Float) -> Unit,
    macros: MacroPositions,
    currentBankName: String?,
    onOpenInstrument: () -> Unit,
    rows: List<ParameterRow>,
    valueOf: (ParameterId) -> Float,
    outputOf: (ParameterId) -> Float,
    pitch: PitchState,
    dispatch: (Action) -> Unit,
    onApplyChip: (EffectChip) -> Unit,
    glyphs: NumberGlyphs,
    shown: (String) -> String,
    uiLog: UiLog?,
) {
    val listState = rememberLazyListState()
    LaunchedEffect(expandedCard) {
        val target = expandedCard ?: return@LaunchedEffect
        val index = cards.indexOfFirst { it.id == target }
        // The head items come first.
        if (index >= 0) listState.animateScrollToItem(index + PRO_HEAD_ITEMS)
    }
    var gesturesOpen by remember { mutableStateOf(false) }
    var shapeOpen by remember { mutableStateOf(false) }
    val uiWriter = rememberUiLineWriter(uiLog)
    val liveState = shown(stringResource(Res.string.fx_live_state))

    LazyColumn(state = listState, modifier = Modifier.fillMaxSize()) {
        item(key = INSTRUMENT_ITEM_KEY) {
            Column(Modifier.fillMaxWidth()) {
                NavRow(
                    label = shown(stringResource(Res.string.fx_instrument_label)),
                    onClick = onOpenInstrument,
                    modifier = Modifier.uiTarget(uiWriter, "instrumentRow"),
                    caption = currentBankName?.let(shown),
                    chevronDown = true,
                )
                Divider()
            }
        }
        item(key = SHAPE_ITEM_KEY) {
            val title = shown(stringResource(Res.string.fx_shape_title))
            Column(Modifier.fillMaxWidth()) {
                CardShell(
                    title = title,
                    sounding = false,
                    soundingDescription = liveState,
                    expanded = shapeOpen,
                    expandDescription =
                        stringResource(if (shapeOpen) Res.string.fx_collapse_card_desc else Res.string.fx_expand_card_desc, title),
                    onToggleExpand = { shapeOpen = !shapeOpen },
                ) {
                    ShapeSection(
                        macros = macros,
                        onSetMacro = { macro, position -> dispatch(SetMacro(macro, position, ActionSource.User)) },
                        shown = shown,
                    )
                }
                Divider()
            }
        }
        item(key = GESTURES_ITEM_KEY) {
            val title = shown(stringResource(Res.string.fx_gestures_title))
            Column(Modifier.fillMaxWidth()) {
                CardShell(
                    title = title,
                    sounding = false,
                    soundingDescription = liveState,
                    expanded = gesturesOpen,
                    expandDescription =
                        stringResource(if (gesturesOpen) Res.string.fx_collapse_card_desc else Res.string.fx_expand_card_desc, title),
                    onToggleExpand = { gesturesOpen = !gesturesOpen },
                ) {
                    GesturesSection(gestureSlots, onSetGestureSlot, macroStrengths, onSetMacroStrength, rows, shown)
                }
                Divider()
            }
        }
        itemsIndexed(cards, key = { _, card -> card.id.key }) { _, card ->
            val title = shown(keyedText(cardTitleKey(card.id)))
            val isExpanded = expandedCard == card.id
            val visDesc =
                stringResource(
                    if (card.visible) Res.string.fx_tab_visible_desc else Res.string.fx_tab_hidden_desc,
                    title,
                )
            val expDesc =
                stringResource(
                    if (isExpanded) Res.string.fx_collapse_card_desc else Res.string.fx_expand_card_desc,
                    title,
                )
            Column(Modifier.fillMaxWidth()) {
                CardShell(
                    title = title,
                    sounding = card.sounding,
                    soundingDescription = liveState,
                    on = card.on,
                    onToggleOn = onToggleOnOf(card, dispatch),
                    visible = card.visible,
                    visibleDescription = visDesc,
                    onToggleVisible = { dispatch(SetFxTabVisible(card.id, !card.visible, ActionSource.User)) },
                    expanded = isExpanded,
                    expandDescription = expDesc,
                    onToggleExpand = { onToggleExpand(card.id) },
                ) {
                    FxCardBody(
                        card = card,
                        rows = rows,
                        valueOf = valueOf,
                        outputOf = outputOf,
                        pitch = pitch,
                        dispatch = dispatch,
                        onApplyChip = onApplyChip,
                        glyphs = glyphs,
                        shown = shown,
                        uiLog = uiLog,
                    )
                }
                Divider()
            }
        }
    }
}
