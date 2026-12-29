package com.pdcraft.zenezing.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import com.pdcraft.zenezing.ui.theme.AppTheme

/** The Visible eye of a Pro item's head: open while [visible] (shown as a Quick tab), crossed out and muted while hidden. */
@Composable
internal fun VisibleEye(visible: Boolean, description: String, onToggle: () -> Unit, modifier: Modifier = Modifier) {
    val theme = AppTheme.values
    Box(
        modifier =
            modifier
                .size(theme.sizes.touchTarget)
                .clickable(role = Role.Switch, onClick = onToggle)
                .semantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) {
        GlyphIcon(art = if (visible) EyeIcon else EyeOffIcon, tint = if (visible) theme.colors.text else theme.colors.muted)
    }
}
