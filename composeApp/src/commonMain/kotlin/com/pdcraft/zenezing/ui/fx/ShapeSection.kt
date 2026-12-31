package com.pdcraft.zenezing.ui.fx

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.pdcraft.zenezing.domain.gesture.Macro
import com.pdcraft.zenezing.domain.gesture.MacroPositions
import com.pdcraft.zenezing.ui.components.SliderRow
import com.pdcraft.zenezing.ui.resources.Res
import com.pdcraft.zenezing.ui.resources.common_unit_percent
import com.pdcraft.zenezing.ui.theme.AppTheme
import org.jetbrains.compose.resources.stringResource

/**
 * The Shape section: one slider per macro at its saved position; a drag calls [onSetMacro] with the new position, 0..1.
 * On [CardColumns.Two] (the piano) the sliders stand in two columns with the smallest gaps, for its short view area.
 */
@Composable
internal fun ShapeSection(macros: MacroPositions, onSetMacro: (Macro, Float) -> Unit, shown: (String) -> String, columns: CardColumns) {
    val theme = AppTheme.values
    val compact = columns == CardColumns.Two
    val gap = if (compact) theme.spacing.labelGap else theme.spacing.small
    Column(
        Modifier.fillMaxWidth().padding(vertical = gap),
        verticalArrangement = Arrangement.spacedBy(gap),
    ) {
        for (line in Macro.entries.chunked(columns.count)) {
            EvenLine(line, columns.count) { macro, cellModifier ->
                val position = macros.of(macro)
                SliderRow(
                    label = shown(keyedText(macroKey(macro))),
                    valueText = shown(stringResource(Res.string.common_unit_percent, percentText(position))),
                    position = position,
                    onPositionChange = { onSetMacro(macro, it) },
                    modifier = cellModifier,
                    compact = compact,
                )
            }
        }
    }
}
