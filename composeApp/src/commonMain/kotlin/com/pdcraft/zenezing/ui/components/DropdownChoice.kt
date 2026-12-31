package com.pdcraft.zenezing.ui.components

import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import com.pdcraft.zenezing.ui.theme.AppTheme

/**
 * A drop-down in a row: the chosen name with a chevron; a tap opens a menu of [items] with the chosen one marked, and a pick closes it.
 * Both wear the chosen outline: the plain one is lost on a chosen row, and the menu has the colour of the list under it.
 * The chooser contract of [RadioList]: [items] are the shown names, [selected] the chosen index, [onSelect] gets a picked index. [label]
 * is the drop-down's spoken name, the chosen name its state. [itemModifier] carries each menu item's trace target. The tap on the
 * trigger is consumed here, so the row it sits in is not chosen by it.
 */
@Suppress("LongParameterList") // The chooser contract, the spoken label and the trace targets of the menu and of the trigger.
@Composable
internal fun DropdownChoice(
    items: List<String>,
    selected: Int,
    onSelect: (Int) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    itemModifier: (Int) -> Modifier = { Modifier },
) {
    val theme = AppTheme.values
    val look = theme.controls
    var expanded by remember { mutableStateOf(false) }
    val chosenName = items[selected]
    Box(modifier) {
        Row(
            modifier =
                Modifier
                    .heightIn(min = theme.sizes.controlRow)
                    .clip(look.shape)
                    .border(look.chosenBorder, look.shape)
                    .clickable(role = Role.DropdownList, onClick = { expanded = true })
                    .padding(horizontal = theme.spacing.medium)
                    .semantics(mergeDescendants = true) {
                        contentDescription = label
                        stateDescription = chosenName
                    },
            horizontalArrangement = Arrangement.spacedBy(theme.spacing.small),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(text = chosenName, style = theme.text.label)
            GlyphIcon(art = ChevronDownIcon)
        }
        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
            shape = look.shape,
            containerColor = theme.colors.background,
            border = look.chosenBorder,
        ) {
            for (index in items.indices) {
                val chosen = index == selected
                DropdownMenuItem(
                    text = {
                        Text(text = items[index], style = theme.text.label, fontWeight = if (chosen) look.chosenWeight else null)
                    },
                    onClick = {
                        expanded = false
                        onSelect(index)
                    },
                    modifier = itemModifier(index).semantics { this.selected = chosen },
                    leadingIcon = { RadioButton(selected = chosen, onClick = null) },
                )
            }
        }
    }
}
