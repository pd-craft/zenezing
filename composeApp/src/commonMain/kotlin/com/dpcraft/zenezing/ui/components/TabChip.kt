package com.dpcraft.zenezing.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import com.dpcraft.zenezing.ui.theme.AppTheme

/**
 * One effect's tab in a wrapping tab strip, a touch target tall: a dot while the effect is [on], the live mark while a slide sounds it
 * ([sounding], spoken as [soundingDescription]; its room is always kept so the strip never reflows), and the [title]. The [selected]
 * tab is raised to the card's fill and underlined in the accent; the others sit on the page with a hairline under them.
 */
@Suppress("LongParameterList") // Flat tab flags avoid a state holder per recomposition.
@Composable
fun TabChip(
    title: String,
    selected: Boolean,
    on: Boolean,
    sounding: Boolean,
    soundingDescription: String,
    onSelect: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val theme = AppTheme.values
    val look = theme.controls
    val lineColor = theme.colors.line
    val accent = theme.colors.accent
    val hairline = theme.sizes.hairlineBorder
    val indicator = theme.sizes.tabIndicatorHeight
    // The strip's dividers: a hairline at every tab's end; under the tab the accent underline when chosen, else a hairline.
    val frame =
        Modifier.background(if (selected) look.cardFill else theme.colors.surface).drawBehind {
            val linePx = hairline.toPx()
            drawRect(color = lineColor, topLeft = Offset(size.width - linePx, 0f), size = Size(linePx, size.height))
            val underPx = if (selected) indicator.toPx() else linePx
            drawRect(
                color = if (selected) accent else lineColor,
                topLeft = Offset(0f, size.height - underPx),
                size = Size(size.width, underPx),
            )
        }
    Row(
        modifier =
            modifier
                .height(theme.sizes.touchTarget)
                .then(frame)
                .selectable(selected = selected, role = Role.Tab, onClick = onSelect)
                .semantics { if (sounding) stateDescription = soundingDescription }
                .padding(horizontal = theme.spacing.small),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(theme.spacing.labelGap),
    ) {
        if (on) Box(Modifier.size(theme.sizes.activeDotSize).background(theme.colors.accent, CircleShape))
        Box(Modifier.liveMark(look.liveMark, shown = sounding))
        Text(
            text = title,
            style = theme.text.body,
            fontWeight = if (selected) look.tabChosenWeight else null,
            color = if (selected) theme.colors.text else theme.colors.muted,
            maxLines = 1,
        )
    }
}
