package com.dpcraft.zenezing.ui.fx

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.dpcraft.zenezing.domain.catalogue.EffectChip
import com.dpcraft.zenezing.domain.catalogue.FxCardId
import com.dpcraft.zenezing.domain.catalogue.ParameterCatalogue
import com.dpcraft.zenezing.domain.catalogue.ParameterId
import com.dpcraft.zenezing.services.state.api.Action
import com.dpcraft.zenezing.services.state.api.ActionSource
import com.dpcraft.zenezing.services.state.api.PlayView
import com.dpcraft.zenezing.services.state.api.SetGestureSlot
import com.dpcraft.zenezing.services.state.api.SetMacroStrength
import com.dpcraft.zenezing.services.state.api.SetParameter
import com.dpcraft.zenezing.services.state.api.ShowView
import com.dpcraft.zenezing.services.state.api.State
import com.dpcraft.zenezing.services.state.api.cardsFor
import com.dpcraft.zenezing.services.state.api.output
import com.dpcraft.zenezing.ui.components.Panel
import com.dpcraft.zenezing.ui.markers.UiLog

/**
 * The Play view's effects panel: reads [state] and sends changes to [dispatch]. [view] Quick shows the tab view (the visible cards as
 * wrapping tabs, the selected card open below); Pro shows the Instrument row, the Shape and Gestures sections, then all 13 cards
 * (collapsed by default, one open at a time). [currentBankName] is the playing bank's name, null when none; [onOpenInstrument] opens
 * the bank list.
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
    fullScreen: Boolean = true,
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
        fullScreen = fullScreen,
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
    fullScreen: Boolean = true,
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

    Panel(fullScreen = fullScreen, modifier = modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            if (view == PlayView.Quick) {
                QuickRoot(
                    visibleCards = visibleCards,
                    activeTab = activeTab,
                    onSelectTab = { selectedTab = it },
                    onOpenPro = { dispatch(ShowView(PlayView.Pro, ActionSource.User)) },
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
                    gestureSlots = state.gestureSlots,
                    onSetGestureSlot = { direction, slot -> dispatch(SetGestureSlot(direction, slot, ActionSource.User)) },
                    macroStrengths = state.macroStrengths,
                    onSetMacroStrength = { effect, percent -> dispatch(SetMacroStrength(effect, percent, ActionSource.User)) },
                    macros = state.macros,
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
