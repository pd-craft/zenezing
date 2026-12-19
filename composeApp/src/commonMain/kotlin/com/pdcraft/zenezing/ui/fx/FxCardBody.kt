package com.pdcraft.zenezing.ui.fx

import androidx.compose.runtime.Composable
import com.pdcraft.zenezing.domain.catalogue.EffectChip
import com.pdcraft.zenezing.domain.catalogue.ParameterId
import com.pdcraft.zenezing.domain.catalogue.ParameterRow
import com.pdcraft.zenezing.domain.pitch.PitchState
import com.pdcraft.zenezing.services.state.api.Action
import com.pdcraft.zenezing.services.state.api.ActionSource
import com.pdcraft.zenezing.services.state.api.FxCardState
import com.pdcraft.zenezing.services.state.api.SetEffect
import com.pdcraft.zenezing.services.state.api.SetFineTuneCents
import com.pdcraft.zenezing.services.state.api.SetOctave
import com.pdcraft.zenezing.services.state.api.SetParameter
import com.pdcraft.zenezing.services.state.api.SetTranspose
import com.pdcraft.zenezing.ui.markers.UiLog

/** The effect's On/Off for its card's switch; null for a card without one. */
internal fun onToggleOnOf(card: FxCardState, dispatch: (Action) -> Unit): ((Boolean) -> Unit)? =
    if (card.hasSwitch) {
        { on -> card.id.effect?.let { dispatch(SetEffect(it, on, ActionSource.User)) } }
    } else {
        null
    }

/** Shared wiring of [EffectCardContent] (including Pitch controls) used by both the Quick and the Pro cards. */
@Suppress("LongParameterList")
@Composable
internal fun FxCardBody(
    card: FxCardState,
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
    EffectCardContent(
        cardId = card.id,
        hint = shown(keyedText(cardHintKey(card.id))),
        rows = rows,
        rowIds = card.rowIds,
        valueOf = valueOf,
        outputOf = outputOf,
        resting = card.resting,
        onSetParameter = { id, value -> dispatch(SetParameter(id, value, ActionSource.User)) },
        chips = card.chips,
        pickedChipIndex = card.pickedChipIndex,
        onApplyChip = onApplyChip,
        glyphs = glyphs,
        shown = shown,
        uiLog = uiLog,
        pitchContent = {
            PitchCardControls(
                pitch = pitch,
                glyphs = glyphs,
                onTranspose = { dispatch(SetTranspose(it, ActionSource.User)) },
                onOctave = { dispatch(SetOctave(it, ActionSource.User)) },
                onFineTuneCents = { dispatch(SetFineTuneCents(it, ActionSource.User)) },
                shown = shown,
                uiLog = uiLog,
            )
        },
    )
}
