package com.pdcraft.zenezing.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import com.pdcraft.zenezing.ui.theme.AppTheme

/**
 * A list of options, one row each: a radio mark and the name; the chosen row in the theme's chosen look. The chooser contract of
 * [SegmentedRow]: [items] are the shown names, [selected] the chosen index (none when out of range), [onSelect] gets a tapped index.
 * [itemModifier] carries each row's trace target. [dataNames]: the items are data names (bank, sample, preset), one line each, cut with
 * an ellipsis and spoken in full; fixed names wrap. [trailing] places a control after row [index]'s name; it takes no room when it draws
 * nothing. The control takes its own taps, so they do not choose the row.
 */
@Suppress("LongParameterList") // The chooser contract plus the per-row trace targets, the name kind and the row's trailing control.
@Composable
internal fun RadioList(
    items: List<String>,
    selected: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    itemModifier: (Int) -> Modifier = { Modifier },
    dataNames: Boolean = false,
    trailing: @Composable (index: Int) -> Unit = {},
) {
    val theme = AppTheme.values
    val look = theme.controls
    // As wide as the widest row, so every chosen fill spans the list; a caller's fill width wins.
    Column(modifier.width(IntrinsicSize.Max).selectableGroup()) {
        for (index in items.indices) {
            val chosen = index == selected
            val name = items[index]
            Row(
                modifier =
                    itemModifier(index)
                        .fillMaxWidth()
                        .heightIn(min = theme.sizes.controlRow)
                        .clip(look.shape)
                        .then(if (chosen) Modifier.background(look.chosenFill).border(look.chosenBorder, look.shape) else Modifier)
                        .selectable(selected = chosen, role = Role.RadioButton, onClick = { onSelect(index) })
                        .padding(horizontal = theme.spacing.medium),
                horizontalArrangement = Arrangement.spacedBy(theme.spacing.small),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                RadioButton(selected = chosen, onClick = null)
                Text(
                    text = name,
                    modifier = if (dataNames) Modifier.semantics { contentDescription = name } else Modifier,
                    style = theme.text.label,
                    fontWeight = if (chosen) look.chosenWeight else null,
                    maxLines = if (dataNames) 1 else Int.MAX_VALUE,
                    overflow = if (dataNames) TextOverflow.Ellipsis else TextOverflow.Clip,
                )
                trailing(index)
            }
        }
    }
}
