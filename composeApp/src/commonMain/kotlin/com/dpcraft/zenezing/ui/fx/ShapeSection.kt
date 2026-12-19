package com.dpcraft.zenezing.ui.fx

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.dpcraft.zenezing.domain.gesture.Macro
import com.dpcraft.zenezing.domain.gesture.MacroPositions
import com.dpcraft.zenezing.ui.components.SliderRow
import com.dpcraft.zenezing.ui.resources.Res
import com.dpcraft.zenezing.ui.resources.common_unit_percent
import com.dpcraft.zenezing.ui.theme.AppTheme
import org.jetbrains.compose.resources.stringResource

/** The Shape section: one slider per macro at its saved position; a drag calls [onSetMacro] with the new position, 0..1. */
@Composable
internal fun ShapeSection(macros: MacroPositions, onSetMacro: (Macro, Float) -> Unit, shown: (String) -> String) {
    val theme = AppTheme.values
    Column(
        Modifier.fillMaxWidth().padding(vertical = theme.spacing.small),
        verticalArrangement = Arrangement.spacedBy(theme.spacing.small),
    ) {
        for (macro in Macro.entries) {
            val position = macros.of(macro)
            SliderRow(
                label = shown(keyedText(macroKey(macro))),
                valueText = shown(stringResource(Res.string.common_unit_percent, strengthAt(position).toInt().toString())),
                position = position,
                onPositionChange = { onSetMacro(macro, it) },
            )
        }
    }
}
