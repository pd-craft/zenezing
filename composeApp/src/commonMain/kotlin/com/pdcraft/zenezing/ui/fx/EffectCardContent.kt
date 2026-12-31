package com.pdcraft.zenezing.ui.fx

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import com.pdcraft.zenezing.domain.catalogue.EffectChip
import com.pdcraft.zenezing.domain.catalogue.FxCardId
import com.pdcraft.zenezing.domain.catalogue.ParameterId
import com.pdcraft.zenezing.domain.catalogue.ParameterRow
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
 * parameter rows in order, optional Pitch controls slot, one hint line. On [CardColumns.Two] neighbouring sliders stand in two columns,
 * their lines packed; every other row keeps the full width.
 */
@Suppress("LongParameterList", "LongMethod") // Shared stateless card body: slices and callbacks from FxListScreen, one flat list of lines.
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
    columns: CardColumns,
    modifier: Modifier = Modifier,
    pitchContent: (@Composable () -> Unit)? = null,
) {
    val theme = AppTheme.values
    val compact = columns == CardColumns.Two
    val lines = remember(rows, rowIds, columns) { cardLines(rows, rowIds, columns) }
    // A compact slider has no room of its own above it.
    val topRoom = if (compact) Modifier.padding(top = theme.spacing.labelGap) else Modifier
    Column(
        modifier = modifier.fillMaxWidth().then(topRoom).padding(bottom = theme.spacing.small),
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
            for (line in lines) {
                when (line) {
                    is CardLine.Sliders -> EvenLine(line.indices, columns = columns.count) { index, cellModifier ->
                        val id = rowIds[index]
                        CardSliderRow(
                            row = rows[id.index],
                            value = valueOf(id),
                            resting = resting[index],
                            outputOf = { outputOf(id) },
                            glyphs = glyphs,
                            onValueChange = { onSetParameter(id, it) },
                            shown = shown,
                            uiLog = uiLog,
                            compact = compact,
                            modifier = cellModifier,
                        )
                    }
                    is CardLine.Switch -> {
                        val id = rowIds[line.index]
                        CardSwitchRow(
                            row = rows[id.index],
                            value = valueOf(id),
                            glyphs = glyphs,
                            onValueChange = { onSetParameter(id, it) },
                            shown = shown,
                        )
                    }
                    is CardLine.Choice -> {
                        val id = rowIds[line.index]
                        CardChoiceRow(
                            row = rows[id.index],
                            value = valueOf(id),
                            onValueChange = { onSetParameter(id, it) },
                            shown = shown,
                        )
                    }
                    is CardLine.VolumeRange -> VolumeRangeRow(
                        minRow = rows[line.min.index],
                        maxRow = rows[line.max.index],
                        minDb = valueOf(line.min),
                        maxDb = valueOf(line.max),
                        glyphs = glyphs,
                        onRangeChange = { minDb, maxDb ->
                            onSetParameter(line.min, minDb.toFloat())
                            onSetParameter(line.max, maxDb.toFloat())
                        },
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

/** The row's label; a row a macro moves shows the macro's name. */
@Composable
private fun cardRowLabel(row: ParameterRow, shown: (String) -> String): String {
    val rowLabel = keyedText(labelKey(row))
    val link = row.macro
    return shown(
        if (link is MacroLink) stringResource(Res.string.fx_row_macro_label, rowLabel, keyedText(macroKey(link.macro))) else rowLabel,
    )
}

@Composable
private fun CardSwitchRow(
    row: ParameterRow,
    value: Float,
    glyphs: NumberGlyphs,
    onValueChange: (Float) -> Unit,
    shown: (String) -> String,
) {
    ToggleRow(
        label = cardRowLabel(row, shown),
        stateText = shown(shownText(shownValue(row, value, glyphs))),
        checked = value == row.max,
        onCheckedChange = { onValueChange(if (it) row.max else row.min) },
    )
}

@Composable
private fun CardChoiceRow(
    row: ParameterRow,
    value: Float,
    onValueChange: (Float) -> Unit,
    shown: (String) -> String,
) {
    SegmentedRow(
        label = cardRowLabel(row, shown),
        items = row.choices.map { shown(keyedText(optionKey(it.wireKey))) },
        selected = row.clamp(value).toInt(),
        onSelect = { onValueChange(it.toFloat()) },
    )
}

@Suppress("LongParameterList") // Flat row values and callbacks from the card body.
@Composable
private fun CardSliderRow(
    row: ParameterRow,
    value: Float,
    resting: Float,
    outputOf: () -> Float,
    glyphs: NumberGlyphs,
    onValueChange: (Float) -> Unit,
    shown: (String) -> String,
    uiLog: UiLog?,
    compact: Boolean,
    modifier: Modifier = Modifier,
) {
    val link = row.macro
    val sliderLine = rememberUiLineWriter(uiLog)
    val base = shownText(shownValue(row, value, glyphs))
    SliderRow(
        label = cardRowLabel(row, shown),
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
        modifier = modifier,
        compact = compact,
    )
}
