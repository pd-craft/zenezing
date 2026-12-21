package com.pdcraft.zenezing.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import com.pdcraft.zenezing.ui.theme.AppTheme

/**
 * A row that opens a sub-page: its label, an optional [caption] under it, the Visible eye when [onToggleVisible] is set (a Pro head
 * item), and an arrow at the end ([chevronDown]: a dropdown's arrow).
 */
@Suppress("LongParameterList") // Flat optional parts: each is its value and its callback, unset when the row lacks it.
@Composable
fun NavRow(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    caption: String? = null,
    chevronDown: Boolean = false,
    visible: Boolean = true,
    visibleDescription: String = "",
    onToggleVisible: (() -> Unit)? = null,
) {
    val theme = AppTheme.values
    val tint = theme.colors.muted
    Row(
        modifier =
            modifier
                .fillMaxWidth()
                .heightIn(min = if (caption != null) theme.sizes.controlRowWithCaption else theme.sizes.controlRow)
                .clickable(role = Role.Button, onClick = onClick)
                .padding(horizontal = theme.spacing.medium, vertical = theme.spacing.rowPadding),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(theme.spacing.small),
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(theme.spacing.labelGap)) {
            Text(label, style = theme.text.label)
            if (caption != null) Text(caption, style = theme.text.hint)
        }
        if (onToggleVisible != null) VisibleEye(visible, visibleDescription, onToggleVisible)
        GlyphIcon(art = if (chevronDown) ChevronDownIcon else ChevronRightIcon, tint = tint)
    }
}
