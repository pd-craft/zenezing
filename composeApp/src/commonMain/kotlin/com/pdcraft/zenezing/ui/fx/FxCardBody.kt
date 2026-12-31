package com.pdcraft.zenezing.ui.fx

import androidx.compose.runtime.Composable
import com.pdcraft.zenezing.domain.catalogue.EffectChip
import com.pdcraft.zenezing.domain.catalogue.ParameterId
import com.pdcraft.zenezing.domain.catalogue.ParameterRow
import com.pdcraft.zenezing.domain.pitch.PitchState
import com.pdcraft.zenezing.ui.markers.UiLog

/**
 * Shared wiring of [EffectCardContent] (including Pitch controls) used by both the Quick and the Pro cards; [columns]: Quick's layout
 * gives its own, Pro always passes [CardColumns.One].
 */
@Suppress("LongParameterList")
@Composable
internal fun FxCardBody(
    model: FxCardBodyModel,
    rows: List<ParameterRow>,
    valueOf: (ParameterId) -> Float,
    outputOf: (ParameterId) -> Float,
    pitch: PitchState,
    onApplyChip: (EffectChip) -> Unit,
    glyphs: NumberGlyphs,
    shown: (String) -> String,
    uiLog: UiLog?,
    columns: CardColumns,
) {
    EffectCardContent(
        cardId = model.cardId,
        hint = shown(keyedText(cardHintKey(model.cardId))),
        rows = rows,
        rowIds = model.rowIds,
        valueOf = valueOf,
        outputOf = outputOf,
        resting = model.resting,
        onSetParameter = model.onSetParameter,
        chips = model.chips,
        pickedChipIndex = model.pickedChipIndex,
        onApplyChip = onApplyChip,
        glyphs = glyphs,
        shown = shown,
        uiLog = uiLog,
        columns = columns,
        pitchContent = {
            PitchCardControls(
                pitch = pitch,
                glyphs = glyphs,
                onTranspose = model.onTranspose,
                onOctave = model.onOctave,
                onFineTuneCents = model.onFineTuneCents,
                shown = shown,
                uiLog = uiLog,
            )
        },
    )
}
