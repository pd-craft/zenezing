package com.pdcraft.zenezing.ui.components

import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import com.pdcraft.zenezing.ui.resources.Res
import com.pdcraft.zenezing.ui.resources.logo
import com.pdcraft.zenezing.ui.theme.AppSpacing
import com.pdcraft.zenezing.ui.theme.AppTheme
import org.jetbrains.compose.resources.painterResource
import kotlin.math.roundToInt

// The logo as a word's first letter: the mark's Z reaches from the foot of the "g" to above the capitals, in the text's own measures.

/** The Z's height in capital heights: it brings the app's name out and still leaves free room above and below it in the button. */
private const val LOGO_LETTER_CAPITALS = 1.6f

/** The gap from the mark's right end to the next letter's ink, in capital heights: about the gap between two letters. */
private const val LOGO_LETTER_GAP_CAPITALS = 0.16f

/** The Z in the mark's square (`logo.xml`): its height, and the part of the square above its lowest point. */
private const val LOGO_Z_HEIGHT = 0.925f
private const val LOGO_Z_FOOT = 0.963f

// Roboto's measures in parts of the text size (the phone's font file, weights 400 and 600): a capital's height, the foot of the "g"
// under the baseline, and the empty space the font keeps beside the ink of "i" and "g" (0.057 to 0.069).
private const val CAPITAL_HEIGHT = 0.711f
private const val DESCENDER_DEPTH = 0.208f
private const val SIDE_BEARING = 0.063f

/**
 * A text button on a page, at least a touch target tall; its look comes from [style]. A [ButtonStyle.Header] or [ButtonStyle.Strip] button
 * is a chooser of the header: [selected] shows the chosen look, its [leading] glyph comes before the text, and with no text its
 * [contentDescription] names it. A [ButtonStyle.Strip] button is at least a touch target wide too, so a glyph alone is one.
 * With [textAfterLogo] the button shows the logo as the first letter of [text] and [textAfterLogo] as the rest; it is still named [text].
 */
@Suppress("LongParameterList") // Flat button parameters; the call sites pass the slots directly.
@Composable
internal fun PageActionButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    style: ButtonStyle = ButtonStyle.Primary,
    selected: Boolean = false,
    leading: (@Composable () -> Unit)? = null,
    contentDescription: String? = null,
    textAfterLogo: String? = null,
) {
    val theme = AppTheme.values
    val name = contentDescription ?: text.takeIf { textAfterLogo != null }
    val header = style == ButtonStyle.Header || style == ButtonStyle.Strip
    val chosen = header && selected
    val look =
        when (style) {
            ButtonStyle.Primary -> theme.controls.primaryButton
            ButtonStyle.Secondary -> theme.controls.secondaryButton
            ButtonStyle.Header, ButtonStyle.Strip ->
                theme.controls.chosenButton.takeIf { chosen } ?: theme.controls.secondaryButton
        }
    // One shape for every button, the header's: the page buttons match the header buttons.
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
                .stripMinWidth(style, theme.sizes.touchTarget)
                .then(if (frame != null) Modifier.chosenFrame(frame, shape) { frameAlpha.value } else Modifier)
                .clip(shape)
                .buttonFace(look, shape)
                .then(if (border != null) Modifier.border(border, shape) else Modifier)
                .then(press)
                .then(name?.let { Modifier.semantics { this.contentDescription = it } } ?: Modifier)
                .padding(horizontal = sideMarginOf(style, theme.spacing), vertical = theme.spacing.small),
        contentAlignment = Alignment.Center,
    ) {
        // Content wider than the button's inside runs evenly into the side padding, so a header word stays whole on a narrow screen.
        Row(
            modifier = Modifier.wrapContentWidth(unbounded = true),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(theme.spacing.small),
        ) {
            // The leading glyph takes the face's content colour, as the text does (a knit face's content).
            CompositionLocalProvider(LocalContentColor provides look.content) { leading?.invoke() }
            ButtonLabel(text, textAfterLogo, look.content, if (chosen) theme.controls.chosenWeight else null)
        }
    }
}

/** The piano strip's control is at least a touch target wide, so a glyph alone is one. */
private fun Modifier.stripMinWidth(style: ButtonStyle, touchTarget: Dp): Modifier =
    if (style == ButtonStyle.Strip) widthIn(min = touchTarget) else this

/** The strip's side padding is small, so its names have the room the glyphs leave; the other buttons keep the medium padding. */
private fun sideMarginOf(style: ButtonStyle, spacing: AppSpacing): Dp =
    if (style == ButtonStyle.Strip) spacing.small else spacing.medium

/** The button's [text]; with [textAfterLogo] the logo as its first letter and the rest, silent because the button names the word. */
@Composable
private fun ButtonLabel(text: String, textAfterLogo: String?, color: Color, weight: FontWeight?) {
    val style = AppTheme.values.text.action
    if (textAfterLogo == null) {
        if (text.isNotEmpty()) Text(text = text, style = style, color = color, maxLines = 1, fontWeight = weight)
        return
    }
    // Parts of the scaled size: Android scales large text less than small text, so a part of the unscaled size would come out too big.
    val textSize = with(LocalDensity.current) { style.fontSize.toDp() }
    val bearing = textSize * SIDE_BEARING
    Row(
        // The start padding answers the empty space after the last letter, so the word's ink is centred, not its box.
        modifier = Modifier.clearAndSetSemantics {}.padding(start = bearing),
        horizontalArrangement = Arrangement.spacedBy(textSize * (CAPITAL_HEIGHT * LOGO_LETTER_GAP_CAPITALS) - bearing),
    ) {
        Icon(
            painter = painterResource(Res.drawable.logo),
            contentDescription = null,
            modifier = Modifier.alignBy { 0 }.logoLetter(textSize),
            tint = AppTheme.values.colors.logoLetter,
        )
        Text(text = textAfterLogo, modifier = Modifier.alignByBaseline(), style = style, color = color, maxLines = 1, fontWeight = weight)
    }
}

/**
 * Sizes the mark for text of [textSize] and hangs it on the baseline, its Z's foot level with the foot of the "g". It takes no height:
 * the text alone sets the row's, so the button and its text stand as the other buttons' do.
 */
private fun Modifier.logoLetter(textSize: Dp): Modifier =
    layout { measurable, _ ->
        val side = (textSize * (CAPITAL_HEIGHT * LOGO_LETTER_CAPITALS / LOGO_Z_HEIGHT)).roundToPx()
        val mark = measurable.measure(Constraints.fixed(side, side))
        val top = ((textSize * DESCENDER_DEPTH).toPx() - side * LOGO_Z_FOOT).roundToInt()
        layout(side, 0) { mark.place(0, top) }
    }
