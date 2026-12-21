package com.pdcraft.zenezing.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.TextUnit

/** One text style per text role: size, weight and colour from the type scale and colour roles; call sites name only the role. */
@Suppress("LongParameterList") // Flat immutable style holder, one field per role.
class AppTextStyles(
    /** The app's name on About. */
    val display: TextStyle,
    /** A page's title. */
    val title: TextStyle,
    /** A card's or section's title. */
    val heading: TextStyle,
    /** A control row's label and an option's name. */
    val label: TextStyle,
    /** A label inside a filled slider bar, and a range slider's label beside it. */
    val barLabel: TextStyle,
    /** A slider's shown value with its unit, on the slider's value line. */
    val value: TextStyle,
    /** A stepper's or range slider's shown value with its unit, in the theme's readout look. */
    val readout: TextStyle,
    /** A button's text; the button's style gives its colour. */
    val action: TextStyle,
    /** Secondary prose and small labels: a tab's name, a version line, a group's name. */
    val body: TextStyle,
    /** A hint or caption under a control. */
    val hint: TextStyle,
    /** A small readout in the text colour. */
    val caption: TextStyle,
    /** A one-character symbol on a control (the stepper's − and +, a row's open arrow). */
    val symbol: TextStyle,
    /** A personal sign-off, such as the greeting and name under About's dedication. */
    val signature: TextStyle,
)

internal fun textStylesFor(type: AppTypeScale, colors: AppColors, readoutColor: Color, readoutWeight: FontWeight): AppTextStyles {
    fun style(size: TextUnit, color: Color, weight: FontWeight = FontWeight.Normal) =
        TextStyle(color = color, fontSize = size, fontWeight = weight, fontFamily = type.fontFamily)
    return AppTextStyles(
        display = style(type.display, colors.text),
        title = style(type.title, colors.text),
        heading = style(type.control, colors.text),
        label = style(type.control, colors.text),
        barLabel = style(type.body, colors.text, FontWeight.Medium),
        value = style(type.control, colors.sliderValue, FontWeight.SemiBold),
        readout = style(type.control, readoutColor, readoutWeight),
        action = style(type.control, colors.text, FontWeight.SemiBold),
        body = style(type.body, colors.muted),
        hint = style(type.caption, colors.muted),
        caption = style(type.caption, colors.text),
        symbol = style(type.title, colors.text),
        signature = style(type.control, colors.text).copy(fontStyle = FontStyle.Italic),
    )
}
