package com.pdcraft.zenezing.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import com.pdcraft.zenezing.ui.theme.AppTheme

/**
 * One option of a chooser as a tile, at least a touch target tall: an optional [overline], the option's [title], an optional [caption];
 * the chosen one in the theme's chosen look. The caller arranges the tiles (a row, a grid, a cross); text wraps, never cut.
 */
@Suppress("LongParameterList") // Flat tile texts avoid a holder allocation per recomposition.
@Composable
internal fun ChoiceTile(
    title: String,
    selected: Boolean,
    onSelect: () -> Unit,
    modifier: Modifier = Modifier,
    overline: String? = null,
    caption: String? = null,
) {
    val theme = AppTheme.values
    val look = theme.controls
    Column(
        modifier
            .heightIn(min = theme.sizes.touchTarget)
            .clip(look.shape)
            .then(if (selected) Modifier.background(look.chosenFill) else Modifier)
            .border(if (selected) look.chosenBorder else look.tileBorder, look.shape)
            .selectable(selected = selected, role = Role.RadioButton, onClick = onSelect)
            .padding(horizontal = theme.spacing.small, vertical = theme.spacing.rowPadding),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        if (overline != null) Text(overline, style = theme.text.body, color = look.tileOverline, textAlign = TextAlign.Center)
        Text(
            title,
            style = theme.text.label,
            fontWeight = if (selected) look.chosenWeight else null,
            textAlign = TextAlign.Center,
        )
        if (caption != null) Text(caption, style = theme.text.hint, textAlign = TextAlign.Center)
    }
}
