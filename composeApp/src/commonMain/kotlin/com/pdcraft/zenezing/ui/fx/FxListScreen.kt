package com.pdcraft.zenezing.ui.fx

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SnapshotMutationPolicy
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.pdcraft.zenezing.domain.catalogue.Effect
import com.pdcraft.zenezing.domain.catalogue.EffectChip
import com.pdcraft.zenezing.domain.catalogue.FxCardId
import com.pdcraft.zenezing.domain.catalogue.ParameterCatalogue
import com.pdcraft.zenezing.domain.catalogue.ParameterId
import com.pdcraft.zenezing.services.state.api.Action
import com.pdcraft.zenezing.services.state.api.ActionSource
import com.pdcraft.zenezing.services.state.api.FxCardState
import com.pdcraft.zenezing.services.state.api.PlayView
import com.pdcraft.zenezing.services.state.api.SetEffect
import com.pdcraft.zenezing.services.state.api.SetFineTuneCents
import com.pdcraft.zenezing.services.state.api.SetGestureSlot
import com.pdcraft.zenezing.services.state.api.SetMacro
import com.pdcraft.zenezing.services.state.api.SetMacroStrength
import com.pdcraft.zenezing.services.state.api.SetOctave
import com.pdcraft.zenezing.services.state.api.SetParameter
import com.pdcraft.zenezing.services.state.api.SetTranspose
import com.pdcraft.zenezing.services.state.api.ShowView
import com.pdcraft.zenezing.services.state.api.State
import com.pdcraft.zenezing.services.state.api.cardsFor
import com.pdcraft.zenezing.services.state.api.isSounding
import com.pdcraft.zenezing.services.state.api.output
import com.pdcraft.zenezing.services.state.api.sharesCardValues
import com.pdcraft.zenezing.services.state.api.staticCardsFor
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
internal fun FxListScreen(
    state: State,
    dispatch: (Action) -> Unit,
    uiLog: UiLog?,
    view: PlayView,
    currentBankName: String?,
    onOpenInstrument: () -> Unit,
    quickLayout: QuickLayout,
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
        quickLayout = quickLayout,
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
    quickLayout: QuickLayout,
    modifier: Modifier = Modifier,
) {
    // The sliders' live markers call this at draw time, so a slide redraws them without recomposing their rows.
    val currentState by rememberUpdatedState(state)
    // The state of the last card change: a slide step keeps this instance, so the cards are built again only when a card value moves.
    val cardState by remember { derivedStateOf(cardValuesPolicy) { currentState } }
    val statics = remember(cardState.rows) { staticCardsFor(cardState.rows) }
    val cards = remember(statics, cardState) { cardsFor(statics, cardState) }
    val valueOf = remember(cardState) { cardState::base }
    val outputOf: (ParameterId) -> Float = remember { { id -> output(currentState, id) } }
    // A card's live mark is read per item by rememberSounding; a head item never sounds.
    val soundingOf: (FxCardId) -> Boolean =
        remember {
            { id ->
                val effect = id.effect
                effect is Effect && isSounding(currentState, effect)
            }
        }
    val visibleCards = remember(cards) { cards.filter { it.visible } }
    var selectedTab by remember { mutableStateOf(visibleCards.firstOrNull()?.id ?: FxCardId.Input) }
    val activeTab = if (visibleCards.any { it.id == selectedTab }) selectedTab else visibleCards.firstOrNull()?.id
    var expandedCard by remember { mutableStateOf<FxCardId?>(null) }
    val glyphs = numberGlyphs()

    // Reads currentState: capturing state would make a new callback, and so recompose the whole panel, at every slide step.
    val applyChip: (EffectChip) -> Unit = { chip ->
        for ((key, value) in chip.values) {
            dispatch(SetParameter(ParameterCatalogue.idOf(currentState.rows, key), value, ActionSource.User))
        }
    }
    // A head item's body: under its Pro head, and its Quick tab's open card.
    val headBody: @Composable (FxCardId, CardColumns) -> Unit = { item, columns ->
        when (item) {
            FxCardId.Shape ->
                ShapeSection(state.macros, { macro, position -> dispatch(SetMacro(macro, position, ActionSource.User)) }, shown, columns)
            // The Gestures sliders stay in one column on the piano (owner 2026-12-31), so this body takes no columns.
            FxCardId.Gestures ->
                GesturesSection(
                    state.gestureSlots,
                    { direction, slot -> dispatch(SetGestureSlot(direction, slot, ActionSource.User)) },
                    state.macroStrengths,
                    { effect, percent -> dispatch(SetMacroStrength(effect, percent, ActionSource.User)) },
                    state.rows,
                    shown,
                )
            // Instrument is a Pro row without a body; the cards draw theirs through FxCardBody.
            FxCardId.Instrument,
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
                    valueOf = valueOf,
                    outputOf = outputOf,
                    soundingOf = soundingOf,
                    pitch = state.pitch,
                    dispatch = dispatch,
                    onApplyChip = applyChip,
                    glyphs = glyphs,
                    shown = shown,
                    uiLog = uiLog,
                    layout = quickLayout,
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
                    valueOf = valueOf,
                    outputOf = outputOf,
                    soundingOf = soundingOf,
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

/** The effect's On/Off for its card's switch; null for a card without one. */
internal fun onToggleOnOf(card: FxCardState, dispatch: (Action) -> Unit): ((Boolean) -> Unit)? =
    if (card.hasSwitch) {
        { on ->
            val effect = card.id.effect
            if (effect is Effect) dispatch(SetEffect(effect, on, ActionSource.User))
        }
    } else {
        null
    }

/** A card's body model with the user's actions; both roots call it. */
@Composable
internal fun rememberCardBody(card: FxCardState, dispatch: (Action) -> Unit): FxCardBodyModel {
    // Not remembered by the card: it is new at every step of a slider, and a new callback would recompose the rows that did not move.
    val onSetParameter: (ParameterId, Float) -> Unit =
        remember(dispatch) { { id, value -> dispatch(SetParameter(id, value, ActionSource.User)) } }
    val onTranspose: (Int) -> Unit = remember(dispatch) { { dispatch(SetTranspose(it, ActionSource.User)) } }
    val onOctave: (Int) -> Unit = remember(dispatch) { { dispatch(SetOctave(it, ActionSource.User)) } }
    val onFineTuneCents: (Int) -> Unit = remember(dispatch) { { dispatch(SetFineTuneCents(it, ActionSource.User)) } }
    return remember(card, dispatch) {
        FxCardBodyModel(
            cardId = card.id,
            rowIds = card.rowIds,
            resting = card.resting,
            chips = card.chips,
            pickedChipIndex = card.pickedChipIndex,
            onSetParameter = onSetParameter,
            onTranspose = onTranspose,
            onOctave = onOctave,
            onFineTuneCents = onFineTuneCents,
        )
    }
}

/** Two states that give the same card values count as equal: a slide step keeps the cards of the state before it. */
private val cardValuesPolicy: SnapshotMutationPolicy<State> =
    object : SnapshotMutationPolicy<State> {
        override fun equivalent(a: State, b: State): Boolean = sharesCardValues(a, b)
    }

/** A card's live mark at composition: a derived state, so the item recomposes only when its own Boolean flips. */
@Composable
internal fun rememberSounding(id: FxCardId, soundingOf: (FxCardId) -> Boolean): Boolean =
    remember(id, soundingOf) { derivedStateOf { soundingOf(id) } }.value
