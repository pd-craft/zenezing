package com.pdcraft.zenezing.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchColors
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import com.pdcraft.zenezing.ui.theme.AppTheme

/**
 * An on/off value: label, [stateText] (the switch never shows its state by colour alone) and a switch; the whole row toggles.
 * An optional [hint] sits under the label. Every on/off row of the app is this one.
 */
@Suppress("LongParameterList") // Flat row texts, state and hint; the caller arranges the rows.
@Composable
internal fun ToggleRow(
    label: String,
    stateText: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    hint: String? = null,
) {
    val theme = AppTheme.values
    val spacing = theme.spacing
    Row(
        modifier
            .fillMaxWidth()
            .heightIn(min = theme.sizes.controlRow)
            .toggleable(value = checked, role = Role.Switch, onValueChange = onCheckedChange)
            .padding(horizontal = spacing.medium, vertical = spacing.rowPadding),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(spacing.small),
    ) {
        Column(Modifier.weight(1f)) {
            Text(label, style = theme.text.label)
            if (hint != null) Text(hint, style = theme.text.hint)
        }
        Text(stateText, style = theme.text.label)
        Switch(checked = checked, onCheckedChange = null, colors = appSwitchColors())
    }
}

/** Every switch's colours: the unchecked track takes the theme's switch track. */
@Composable
internal fun appSwitchColors(): SwitchColors = SwitchDefaults.colors(uncheckedTrackColor = AppTheme.values.controls.switchTrack)
