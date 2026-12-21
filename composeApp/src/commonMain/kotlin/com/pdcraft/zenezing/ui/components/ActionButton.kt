package com.pdcraft.zenezing.ui.components

import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import com.pdcraft.zenezing.ui.theme.AppTheme

/**
 * A text button on a page, at least a touch target tall; its look comes from [style]. A [ButtonStyle.Header] button is a chooser of the
 * header: [selected] shows the chosen look, its [leading] glyph comes before the text, and with no text its [contentDescription] names it.
 */
@Suppress("LongParameterList") // Flat button parameters; the call sites pass the slots directly.
@Composable
fun PageActionButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    style: ButtonStyle = ButtonStyle.Primary,
    selected: Boolean = false,
    leading: (@Composable () -> Unit)? = null,
    contentDescription: String? = null,
) {
    val theme = AppTheme.values
    val header = style == ButtonStyle.Header
    val chosen = header && selected
    val look =
        when (style) {
            ButtonStyle.Primary -> theme.controls.primaryButton
            ButtonStyle.Secondary -> theme.controls.secondaryButton
            ButtonStyle.Header ->
                theme.controls.chosenButton.takeIf { chosen } ?: theme.controls.secondaryButton
        }
    // One shape for every button, the header's (owner 2026-12-21: the page buttons match the header buttons).
    val shape = theme.controls.shape
    val border = look.border
    val frame = theme.controls.chosenFrame.takeIf { chosen }
    val frameAlpha = rememberChosenFrameAlpha(chosen, theme.controls.chosenFrame)
    val press =
        if (header) {
            Modifier.selectable(selected = selected, role = Role.Tab, onClick = onClick)
        } else {
            Modifier.clickable(role = Role.Button, onClick = onClick)
        }
    Box(
        modifier =
            modifier
                .heightIn(min = theme.sizes.touchTarget)
                .then(if (frame != null) Modifier.chosenFrame(frame, shape) { frameAlpha.value } else Modifier)
                .clip(shape)
                .buttonFace(look, shape)
                .then(if (border != null) Modifier.border(border, shape) else Modifier)
                .then(press)
                .then(contentDescription?.let { description -> Modifier.semantics { this.contentDescription = description } } ?: Modifier)
                .padding(horizontal = theme.spacing.medium, vertical = theme.spacing.small),
        contentAlignment = Alignment.Center,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(theme.spacing.small)) {
            // The leading glyph takes the face's content colour, as the text does (a knit face's content).
            CompositionLocalProvider(LocalContentColor provides look.content) { leading?.invoke() }
            if (text.isNotEmpty()) {
                Text(
                    text = text,
                    style = theme.text.action,
                    color = look.content,
                    maxLines = 1,
                    fontWeight = if (chosen) theme.controls.chosenWeight else null,
                )
            }
        }
    }
}
