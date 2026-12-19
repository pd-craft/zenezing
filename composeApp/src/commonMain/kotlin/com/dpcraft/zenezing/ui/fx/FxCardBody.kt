package com.dpcraft.zenezing.ui.fx

import androidx.compose.runtime.Composable
import com.dpcraft.zenezing.domain.catalogue.EffectChip
import com.dpcraft.zenezing.domain.catalogue.ParameterId
import com.dpcraft.zenezing.domain.catalogue.ParameterRow
import com.dpcraft.zenezing.domain.pitch.PitchState
import com.dpcraft.zenezing.services.state.api.Action
import com.dpcraft.zenezing.services.state.api.ActionSource
import com.dpcraft.zenezing.services.state.api.FxCardState
import com.dpcraft.zenezing.services.state.api.SetEffect
import com.dpcraft.zenezing.services.state.api.SetFineTuneCents
import com.dpcraft.zenezing.services.state.api.SetOctave
import com.dpcraft.zenezing.services.state.api.SetParameter
import com.dpcraft.zenezing.services.state.api.SetTranspose
import com.dpcraft.zenezing.ui.markers.UiLog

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
