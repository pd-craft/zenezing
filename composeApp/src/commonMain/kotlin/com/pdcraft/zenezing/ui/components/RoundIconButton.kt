package com.pdcraft.zenezing.ui.components

import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import com.pdcraft.zenezing.ui.theme.AppTheme

/**
 * A small round button with the glyph [art] over a picture, named [description]: the drawn circle is smaller than its touch target, which
 * the layout takes. [onTouchDown] hears a finger's down on it, before [onClick] at the lift.
 */
// Not Material's icon button: its ripple ignores the theme's pressed role (PressedIndication), which here fills the circle only.
@Composable
internal fun RoundIconButton(
    art: ImageVector,
    description: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    onTouchDown: (() -> Unit)? = null,
) {
    val theme = AppTheme.values
    val interactions = remember { MutableInteractionSource() }
    Box(
        modifier =
            modifier
                .size(theme.sizes.touchTarget)
                .then(if (onTouchDown == null) Modifier else Modifier.touchDown(onTouchDown))
                .clickable(interactions, indication = null, role = Role.Button, onClick = onClick)
                .semantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier =
                Modifier
                    .size(theme.sizes.roundButton)
                    .clip(CircleShape)
                    .background(theme.colors.control)
                    .border(theme.controls.border, CircleShape)
                    .indication(interactions, LocalIndication.current),
            contentAlignment = Alignment.Center,
        ) {
            GlyphIcon(art = art, tint = theme.colors.text)
        }
    }
}

/** Calls [onDown] while the views get a finger's down, and leaves the touch to the button. */
private fun Modifier.touchDown(onDown: () -> Unit): Modifier =
    pointerInput(onDown) {
        awaitPointerEventScope {
            while (true) {
                if (awaitPointerEvent(PointerEventPass.Initial).type == PointerEventType.Press) onDown()
            }
        }
    }
