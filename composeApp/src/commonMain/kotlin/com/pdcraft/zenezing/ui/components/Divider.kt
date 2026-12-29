package com.pdcraft.zenezing.ui.components

import androidx.compose.foundation.border
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.Modifier
import com.pdcraft.zenezing.ui.theme.AppTheme

/** A hairline between rows ([DividerAxis.Horizontal]) or side-by-side panes ([DividerAxis.Vertical]) in the theme's line colour. */
@Composable
internal fun Divider(modifier: Modifier = Modifier, axis: DividerAxis = DividerAxis.Horizontal) {
    val color = AppTheme.values.colors.line
    when (axis) {
        DividerAxis.Horizontal -> HorizontalDivider(modifier, color = color)
        DividerAxis.Vertical -> VerticalDivider(modifier, color = color)
    }
}

/** A hairline frame around the modifier's area, in the theme's line colour. */
@Composable
@ReadOnlyComposable
internal fun Modifier.hairlineFrame(): Modifier {
    val theme = AppTheme.values
    return border(theme.sizes.hairlineBorder, theme.colors.line)
}
