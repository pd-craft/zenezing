package com.pdcraft.zenezing.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.pdcraft.zenezing.ui.theme.AppTheme

/**
 * A choice parameter: its label over one [ChoiceTile] per item side by side, all as tall as the tallest. The chooser contract shared
 * with [RadioList]: [items] are the shown names, [selected] the chosen index (none when out of range), [onSelect] gets a tapped index.
 */
@Composable
internal fun SegmentedRow(
    label: String,
    items: List<String>,
    selected: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val theme = AppTheme.values
    val spacing = theme.spacing
    Column(
        modifier.fillMaxWidth().padding(horizontal = spacing.medium, vertical = spacing.rowPadding),
        verticalArrangement = Arrangement.spacedBy(spacing.small),
    ) {
        Text(label, style = theme.text.label)
        Row(
            Modifier.fillMaxWidth().height(IntrinsicSize.Min).selectableGroup(),
            horizontalArrangement = Arrangement.spacedBy(spacing.labelGap),
        ) {
            for (index in items.indices) {
                ChoiceTile(
                    title = items[index],
                    selected = index == selected,
                    onSelect = { onSelect(index) },
                    modifier = Modifier.weight(1f).fillMaxHeight(),
                )
            }
        }
    }
}
