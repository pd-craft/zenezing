package com.pdcraft.zenezing.ui.fx

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.pdcraft.zenezing.domain.catalogue.EffectChip
import com.pdcraft.zenezing.domain.catalogue.FxCardId
import com.pdcraft.zenezing.domain.catalogue.ParameterCatalogue
import com.pdcraft.zenezing.domain.catalogue.ParameterId
import com.pdcraft.zenezing.services.state.api.Action
import com.pdcraft.zenezing.services.state.api.ActionSource
import com.pdcraft.zenezing.services.state.api.PlayView
import com.pdcraft.zenezing.services.state.api.SetGestureSlot
import com.pdcraft.zenezing.services.state.api.SetMacro
import com.pdcraft.zenezing.services.state.api.SetMacroStrength
import com.pdcraft.zenezing.services.state.api.SetParameter
import com.pdcraft.zenezing.services.state.api.ShowView
import com.pdcraft.zenezing.services.state.api.State
import com.pdcraft.zenezing.services.state.api.cardsFor
import com.pdcraft.zenezing.services.state.api.output
import com.pdcraft.zenezing.ui.components.Panel
import com.pdcraft.zenezing.ui.markers.UiLog

/**
 * The Play view's effects panel: reads [state] and sends changes to [dispatch]. [view] Quick shows the tab view (the visible items as
 * wrapping tabs, the selected one open below); Pro shows the head items (the Instrument row, the Shape and Gestures sections), then all
 * 13 cards (collapsed by default, one open at a time). [currentBankName] is the playing bank's name, null when none; [onOpenInstrument]
 * opens the bank list.
 */
@Suppress("LongParameterList") // The Play view's panel: the state, its callbacks, the view and the surface.
@Composable
fun FxListScreen(
    state: State,
    dispatch: (Action) -> Unit,
    uiLog: UiLog?,
    view: PlayView,
    currentBankName: String?,
    onOpenInstrument: () -> Unit,
    modifier: Modifier = Modifier,
) {
    FxList(
        state,
        dispatch,
        view = view,
        shown = { it },
        currentBankName = currentBankName,
        onOpenInstrument = onOpenInstrument,
        uiLog = uiLog,
        modifier = modifier,
    )
}

/** [FxListScreen] with every shown string passed through [shown] (the headroom preview lengthens them). */
@Suppress("LongParameterList", "LongMethod")
// Panel root coordinating Quick and Pro view-local state over the derived card list.
@Composable
internal fun FxList(
    state: State,
    dispatch: (Action) -> Unit,
    view: PlayView,
    shown: (String) -> String,
    currentBankName: String?,
    onOpenInstrument: () -> Unit,
    uiLog: UiLog?,
    modifier: Modifier = Modifier,
) {
    val cards = remember(state) { cardsFor(state.rows, state) }
    // The sliders' live markers call this at draw time, so a slide redraws them without recomposing their rows.
    val currentState by rememberUpdatedState(state)
    val outputOf: (ParameterId) -> Float = remember { { id -> output(currentState, id) } }
    val visibleCards = remember(cards) { cards.filter { it.visible } }
    var selectedTab by remember { mutableStateOf(visibleCards.firstOrNull()?.id ?: FxCardId.Input) }
    val activeTab = if (visibleCards.any { it.id == selectedTab }) selectedTab else visibleCards.firstOrNull()?.id
    var expandedCard by remember { mutableStateOf<FxCardId?>(null) }
    val glyphs = numberGlyphs()

    val applyChip: (EffectChip) -> Unit = { chip ->
        for ((key, value) in chip.values) {
            val id = ParameterCatalogue.find(state.rows, key)
            if (id != null) dispatch(SetParameter(id, value, ActionSource.User))
        }
    }
    // A head item's body: under its Pro head, and its Quick tab's open card.
    val headBody: @Composable (FxCardId) -> Unit = { item ->
        when (item) {
            FxCardId.Instrument -> InstrumentRow(currentBankName, onOpenInstrument, shown, uiLog)
            FxCardId.Shape ->
                ShapeSection(state.macros, { macro, position -> dispatch(SetMacro(macro, position, ActionSource.User)) }, shown)
            FxCardId.Gestures ->
                GesturesSection(
                    state.gestureSlots,
                    { direction, slot -> dispatch(SetGestureSlot(direction, slot, ActionSource.User)) },
                    state.macroStrengths,
                    { effect, percent -> dispatch(SetMacroStrength(effect, percent, ActionSource.User)) },
                    state.rows,
                    shown,
                )
            // The cards draw their bodies through FxCardBody.
            FxCardId.Pitch, FxCardId.Input, FxCardId.Filter, FxCardId.InputEq, FxCardId.LoFi, FxCardId.Distortion, FxCardId.Delay,
            FxCardId.Chorus, FxCardId.Shimmer, FxCardId.Reverb, FxCardId.OutputEq, FxCardId.Compressor, FxCardId.Output,
            -> Unit
        }
    }

    Panel(modifier = modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            if (view == PlayView.Quick) {
                QuickRoot(
                    visibleCards = visibleCards,
                    activeTab = activeTab,
                    onSelectTab = { selectedTab = it },
                    onOpenPro = { dispatch(ShowView(PlayView.Pro, ActionSource.User)) },
                    headBody = headBody,
                    rows = state.rows,
                    valueOf = state::base,
                    outputOf = outputOf,
                    pitch = state.pitch,
                    dispatch = dispatch,
                    onApplyChip = applyChip,
                    glyphs = glyphs,
                    shown = shown,
                    uiLog = uiLog,
                )
            } else {
                ProRoot(
                    cards = cards,
                    expandedCard = expandedCard,
                    onToggleExpand = { cardId -> expandedCard = if (expandedCard == cardId) null else cardId },
                    headBody = headBody,
                    currentBankName = currentBankName,
                    onOpenInstrument = onOpenInstrument,
                    rows = state.rows,
                    valueOf = state::base,
                    outputOf = outputOf,
                    pitch = state.pitch,
                    dispatch = dispatch,
                    onApplyChip = applyChip,
                    glyphs = glyphs,
                    shown = shown,
                    uiLog = uiLog,
                )
            }
        }
    }
}
