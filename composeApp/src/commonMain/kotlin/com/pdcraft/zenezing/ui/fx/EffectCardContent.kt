package com.pdcraft.zenezing.ui.fx

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.pdcraft.zenezing.domain.catalogue.EffectChip
import com.pdcraft.zenezing.domain.catalogue.FxCardId
import com.pdcraft.zenezing.domain.catalogue.OffOn
import com.pdcraft.zenezing.domain.catalogue.ParameterCatalogue
import com.pdcraft.zenezing.domain.catalogue.ParameterId
import com.pdcraft.zenezing.domain.catalogue.ParameterRow
import com.pdcraft.zenezing.domain.catalogue.ParameterUnit
import com.pdcraft.zenezing.domain.catalogue.clamp
import com.pdcraft.zenezing.domain.catalogue.fromNormalised
import com.pdcraft.zenezing.domain.catalogue.toNormalised
import com.pdcraft.zenezing.domain.gesture.MacroLink
import com.pdcraft.zenezing.ui.components.AppText
import com.pdcraft.zenezing.ui.components.SegmentedRow
import com.pdcraft.zenezing.ui.components.SliderRow
import com.pdcraft.zenezing.ui.components.TextRole
import com.pdcraft.zenezing.ui.components.ToggleRow
import com.pdcraft.zenezing.ui.markers.UiLog
import com.pdcraft.zenezing.ui.markers.rememberUiLineWriter
import com.pdcraft.zenezing.ui.markers.uiTarget
import com.pdcraft.zenezing.ui.resources.Res
import com.pdcraft.zenezing.ui.resources.fx_base_result
import com.pdcraft.zenezing.ui.resources.fx_reverb_character_label
import com.pdcraft.zenezing.ui.resources.fx_row_macro_label
import com.pdcraft.zenezing.ui.theme.AppTheme
import org.jetbrains.compose.resources.stringResource

/**
 * Shared card body rendered identically in Tab view and expanded List view (its head is the card shell's): optional Reverb chips row,
 * parameter rows in order, optional Pitch controls slot, one hint line.
 */
@Suppress("LongParameterList") // Shared stateless card body receiving slices and callbacks from FxListScreen.
@Composable
internal fun EffectCardContent(
    cardId: FxCardId,
    hint: String,
    rows: List<ParameterRow>,
    rowIds: List<ParameterId>,
    valueOf: (ParameterId) -> Float,
    /** The sounding value: the base moved by a live slide (equal to [valueOf] when nothing pushes the row); read at draw time. */
    outputOf: (ParameterId) -> Float,
    /** Each row's value at rest (no slide), in [rowIds] order: a macro-moved row shows it after its base, "base → result". */
    resting: List<Float>,
    onSetParameter: (ParameterId, Float) -> Unit,
    chips: List<EffectChip>,
    pickedChipIndex: Int,
    onApplyChip: (EffectChip) -> Unit,
    glyphs: NumberGlyphs,
    shown: (String) -> String,
    uiLog: UiLog?,
    modifier: Modifier = Modifier,
    pitchContent: (@Composable () -> Unit)? = null,
) {
    val theme = AppTheme.values
    Column(
        modifier = modifier.fillMaxWidth().padding(bottom = theme.spacing.small),
        verticalArrangement = Arrangement.spacedBy(theme.spacing.labelGap),
    ) {
        if (chips.isNotEmpty()) {
            SegmentedRow(
                label = shown(stringResource(Res.string.fx_reverb_character_label)),
                items = chips.map { shown(keyedText(chipKey(it.key))) },
                selected = pickedChipIndex,
                onSelect = { index -> onApplyChip(chips[index]) },
            )
        }
        if (cardId == FxCardId.Pitch && pitchContent != null) {
            pitchContent()
        } else {
            for (index in rowIds.indices) {
                val id = rowIds[index]
                val row = rows[id.index]
                when (row.key) {
                    // The Input Volume's two rows are one range slider, drawn where its min row stands.
                    ParameterCatalogue.KEY_INPUT_VOLUME_MAX -> Unit
                    ParameterCatalogue.KEY_INPUT_VOLUME_MIN -> {
                        val maxId = ParameterCatalogue.idOf(rows, ParameterCatalogue.KEY_INPUT_VOLUME_MAX)
                        VolumeRangeRow(
                            minRow = row,
                            maxRow = rows[maxId.index],
                            minDb = valueOf(id),
                            maxDb = valueOf(maxId),
                            glyphs = glyphs,
                            onRangeChange = { minDb, maxDb ->
                                onSetParameter(id, minDb.toFloat())
                                onSetParameter(maxId, maxDb.toFloat())
                            },
                            shown = shown,
                            uiLog = uiLog,
                        )
                    }
                    else ->
                        CardParameterRow(
                            row = row,
                            value = valueOf(id),
                            resting = resting[index],
                            outputOf = { outputOf(id) },
                            glyphs = glyphs,
                            onValueChange = { onSetParameter(id, it) },
                            shown = shown,
                            uiLog = uiLog,
                        )
                }
            }
        }
        // The hint line.
        AppText(
            text = hint,
            role = TextRole.Hint,
            modifier = Modifier.fillMaxWidth().padding(horizontal = theme.spacing.medium, vertical = theme.spacing.labelGap),
        )
    }
}

@Suppress("LongParameterList") // Internal dispatcher from catalogue row kind to its shared control widget.
@Composable
private fun CardParameterRow(
    row: ParameterRow,
    value: Float,
    resting: Float,
    outputOf: () -> Float,
    glyphs: NumberGlyphs,
    onValueChange: (Float) -> Unit,
    shown: (String) -> String,
    uiLog: UiLog?,
) {
    // A row a macro moves shows the macro's name.
    val rowLabel = keyedText(labelKey(row))
    val link = row.macro
    val label =
        shown(
            if (link is MacroLink) stringResource(Res.string.fx_row_macro_label, rowLabel, keyedText(macroKey(link.macro))) else rowLabel,
        )
    val sliderLine = rememberUiLineWriter(uiLog)
    when {
        // An Off/On choice row is a switch, wherever it is saved (Freeze, Low Cut).
        row.choices == OffOn.entries ->
            ToggleRow(
                label = label,
                stateText = shown(shownText(shownValue(row, value, glyphs))),
                checked = value == row.max,
                onCheckedChange = { onValueChange(if (it) row.max else row.min) },
            )
        row.unit == ParameterUnit.Choice ->
            SegmentedRow(
                label = label,
                items = row.choices.map { shown(keyedText(optionKey(it.wireKey))) },
                selected = row.clamp(value).toInt(),
                onSelect = { onValueChange(it.toFloat()) },
            )
        else -> {
            val base = shownText(shownValue(row, value, glyphs))
            SliderRow(
                label = label,
                valueText =
                    shown(
                        if (link is MacroLink) {
                            stringResource(Res.string.fx_base_result, base, shownText(shownValue(row, resting, glyphs)))
                        } else {
                            base
                        },
                    ),
                position = row.toNormalised(value),
                livePositionProvider = {
                    val output = outputOf()
                    if (output != value) row.toNormalised(output) else Float.NaN
                },
                onPositionChange = { onValueChange(row.fromNormalised(it)) },
                onReset = { onValueChange(row.default) },
                trackModifier = Modifier.uiTarget(sliderLine, "slider.${row.key}"),
            )
        }
    }
}
