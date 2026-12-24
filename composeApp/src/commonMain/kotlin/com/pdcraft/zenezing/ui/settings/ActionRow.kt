package com.pdcraft.zenezing.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.pdcraft.zenezing.ui.components.ButtonStyle
import com.pdcraft.zenezing.ui.components.PageActionButton
import com.pdcraft.zenezing.ui.theme.AppTheme

/** A full-width Settings row with one centred Secondary button (a Reset confirm, a state file picker); [text] is its label. */
@Composable
internal fun ActionRow(text: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val spacing = AppTheme.values.spacing
    Row(
        modifier.fillMaxWidth().padding(horizontal = spacing.medium, vertical = spacing.small),
        horizontalArrangement = Arrangement.Center,
    ) {
        PageActionButton(text, onClick, style = ButtonStyle.Secondary)
    }
}
