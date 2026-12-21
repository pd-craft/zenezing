package com.pdcraft.zenezing.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.BadgedBox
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
import com.pdcraft.zenezing.ui.theme.AppSizes
import com.pdcraft.zenezing.ui.theme.AppTheme

/**
 * One effect's tab in a wrapping tab strip, [AppSizes.tabHeight] tall: its [title] centred, and a badge on its top-end corner, a dot
 * while the effect is [on] inside the live mark while a slide sounds it ([sounding], spoken as [soundingDescription]); the badge takes
 * no room, so the label never moves and the strip never reflows. The [selected] tab is filled in the theme's chosen tab fill and
 * underlined in the accent; the others sit plain on the page.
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
    val accent = theme.colors.accent
    val indicator = theme.sizes.tabIndicatorHeight
    // No dividers between tabs (owner 2026-12-21, sixth round): only the chosen tab's accent underline.
    val underline =
        Modifier.drawBehind {
            val underPx = indicator.toPx()
            drawRect(color = accent, topLeft = Offset(0f, size.height - underPx), size = Size(size.width, underPx))
        }
    // The badge keeps the live mark's size even when empty: wider than Material's 6 dp dot, BadgedBox (material3 1.5.0) then always
    // puts it 12 dp in from the end and its top 4 dp down, inside the chip and above the label's line.
    BadgedBox(
        badge = {
            // The dot sits at the live mark's end, not its centre, and the mark is nudged right and down ([AppSizes.tabBadgeNudge]).
            Box(
                Modifier.offset(theme.sizes.tabBadgeNudge.x, theme.sizes.tabBadgeNudge.y).liveMark(look.liveMark, shown = sounding),
                contentAlignment = Alignment.CenterEnd,
            ) {
                if (on) Box(Modifier.size(theme.sizes.activeDotSize).background(accent, CircleShape))
            }
        },
        modifier =
            modifier
                .height(theme.sizes.tabHeight)
                .then(if (selected) Modifier.background(look.tabChosenFill).then(underline) else Modifier)
                .selectable(selected = selected, role = Role.Tab, onClick = onSelect)
                .semantics { if (sounding) stateDescription = soundingDescription },
    ) {
        Text(
            text = title,
            modifier = Modifier.padding(horizontal = theme.spacing.small),
            style = theme.text.body,
            fontWeight = if (selected) look.tabChosenWeight else null,
            color = if (selected) theme.colors.text else look.tabUnchosenLabel,
            maxLines = 1,
        )
    }
}
