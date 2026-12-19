package com.pdcraft.zenezing.ui.theme

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import com.pdcraft.zenezing.ui.components.FrostSliderSkin
import com.pdcraft.zenezing.ui.components.PlainSliderSkin
import com.pdcraft.zenezing.ui.components.SliderSkin

/** A button style's look: its fill, its text colour and its outline (none on a filled button); a [knit] face replaces the fill. */
class ButtonLook(val container: Color, val content: Color, val border: BorderStroke?, val knit: KnitLook? = null)

/** The mark of a card or tab whose effect a slide sounds away from its saved values. */
class LiveMarkLook(val shape: Shape, val color: Color, val size: Dp, val stroke: Dp)

/**
 * A slider's value line glow: [glow] at [glowAlpha] on the line fading out over [reach] each way, and a bright [core] at full
 * opacity fading out over [coreReach].
 */
class SliderGlow(val glow: Color, val glowAlpha: Float, val reach: Dp, val core: Color, val coreReach: Dp)

private val TabChosenWeight = FontWeight.SemiBold

/**
 * The control looks that differ between themes, one instance per [ThemePreset]; [controlLooksFor] resolves them into [AppControlLooks].
 */
@Suppress("LongParameterList") // Flat immutable value holder, one field per per-theme look.
class ControlValues(
    /** A slider bar while it is dragged. */
    val sliderDragFill: Color,
    /** A stepper's outline. */
    val stepperBorder: BorderStroke,
    /** A switch's track while it is off. */
    val switchTrack: Color,
    /** The chosen option's name on every chooser (not the effect tabs, which keep [AppControlLooks.tabChosenWeight]). */
    val chosenWeight: FontWeight,
    /** A tile's overline. */
    val tileOverline: Color,
    /** An unchosen tile's outline. */
    val tileBorder: BorderStroke,
    /** A stepper's and a range slider's shown value. */
    val readoutColor: Color,
    val readoutWeight: FontWeight,
)

/** One look per control kind; components read their kind's look, call sites pass no colour or size. */
@Suppress("LongParameterList") // Flat immutable look holder, one field per kind.
class AppControlLooks(
    /** Every control's outline: buttons, steppers, slider bars, unchosen options, cards. */
    val border: BorderStroke,
    /** A control's corners. */
    val shape: Shape,
    /** The chosen option of every chooser: [chosenFill] inside [chosenBorder], its name in [chosenWeight] (not by colour alone). */
    val chosenFill: Color,
    val chosenBorder: BorderStroke,
    val chosenWeight: FontWeight,
    /** An effect tab's chosen name, semibold in every theme. */
    val tabChosenWeight: FontWeight,
    /** A slider bar while it is dragged. */
    val sliderDragFill: Color,
    /** A stepper's outline. */
    val stepperBorder: BorderStroke,
    /** A switch's track while it is off. */
    val switchTrack: Color,
    /** A tile's overline. */
    val tileOverline: Color,
    /** An unchosen tile's outline. */
    val tileBorder: BorderStroke,
    val primaryButton: ButtonLook,
    val secondaryButton: ButtonLook,
    /** An effect card's box. */
    val cardFill: Color,
    val liveMark: LiveMarkLook,
    /** Null: the value line does not glow. */
    val sliderGlow: SliderGlow?,
    /** A slider bar's drawing: the Studio fill, or the Christmas frost bar. */
    val sliderSkin: SliderSkin,
    /** The chosen header button and chosen favourite: the chosen fill in its border, or the knit in Christmas. */
    val chosenButton: ButtonLook,
    /** An unchosen favourite's face by position ([favouriteFaceAt] wraps it): its own knit in Christmas, else no fill with its outline. */
    val favouriteFaces: List<ButtonLook>,
)

@Suppress("LongParameterList") // Flat resolver: one argument per theme slot it resolves.
internal fun controlLooksFor(
    colors: AppColors,
    sizes: AppSizes,
    radii: AppRadii,
    sliderGlow: SliderGlow?,
    frost: FrostLook?,
    values: ControlValues,
    knit: KnitLook?,
    chosenKnit: KnitLook?,
    favouriteKnits: List<KnitLook>?,
): AppControlLooks {
    val border = BorderStroke(sizes.hairlineBorder, colors.cardBorder)
    val chosenBorder = BorderStroke(sizes.hairlineBorder, colors.accent)
    // A knit face replaces the fill and the outline: it draws its own edge.
    return AppControlLooks(
        border = border,
        shape = RoundedCornerShape(radii.control),
        chosenFill = colors.chosen,
        chosenBorder = chosenBorder,
        chosenWeight = values.chosenWeight,
        tabChosenWeight = TabChosenWeight,
        sliderDragFill = values.sliderDragFill,
        stepperBorder = values.stepperBorder,
        switchTrack = values.switchTrack,
        tileOverline = values.tileOverline,
        tileBorder = values.tileBorder,
        primaryButton = ButtonLook(container = colors.accent, content = knit?.content ?: colors.onAccent, border = null, knit = knit),
        secondaryButton = ButtonLook(
            container = colors.control,
            content = knit?.content ?: colors.text,
            border = if (knit == null) border else null,
            knit = knit,
        ),
        cardFill = colors.cardSurface,
        liveMark = LiveMarkLook(shape = CircleShape, color = colors.live, size = sizes.liveMarkSize, stroke = sizes.liveMarkStroke),
        sliderGlow = sliderGlow,
        sliderSkin = frost?.let { FrostSliderSkin(it) } ?: PlainSliderSkin,
        chosenButton = ButtonLook(
            container = colors.chosen,
            content = chosenKnit?.content ?: colors.text,
            border = if (chosenKnit == null) chosenBorder else null,
            knit = chosenKnit,
        ),
        favouriteFaces = favouriteKnits?.map { favourite ->
            ButtonLook(container = Color.Transparent, content = favourite.content, border = null, knit = favourite)
        } ?: listOf(
            ButtonLook(
                container = Color.Transparent,
                content = knit?.content ?: colors.text,
                border = if (knit == null) border else null,
                knit = knit,
            ),
        ),
    )
}

/** The face of the unchosen favourite at [slot]: the faces wrap, so a theme with one face gives it to every slot. */
internal fun favouriteFaceAt(faces: List<ButtonLook>, slot: Int): ButtonLook = faces[slot % faces.size]
