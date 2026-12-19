package com.pdcraft.zenezing.ui.components

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import com.pdcraft.zenezing.ui.theme.FrostLook

// The snowflake forms of the solid crystal set: a star (six arms), a plate (a hexagon in its centre) and a dendrite (six arms with side
// branches). The snowfall mixes them by flake serial, the frost bar by size; each form is drawn once per size into an image.

// A flake's art is 100 units across, drawn at the size of its image.
private const val FLAKE_VIEWPORT = 100f

/** A flake of [form], [sizePx] across, in [color]: drawn once here; the snowfall and the frost bar stamp it with alpha. */
internal fun flakeImage(form: FlakeForm, sizePx: Int, color: Color, density: Density): ImageBitmap {
    val image = ImageBitmap(sizePx, sizePx)
    val art = flakeArt(form, color).prepared()
    CanvasDrawScope().draw(density, LayoutDirection.Ltr, Canvas(image), Size(sizePx.toFloat(), sizePx.toFloat())) {
        drawArt(art, Offset.Zero, size.width)
    }
    return image
}

/** The form of a frost flake [diameter] across at layout [index], by the bar's [look]: a star, a star or a plate, or a dendrite. */
internal fun frostFlakeForm(diameter: Dp, index: Int, look: FrostLook): FlakeForm =
    when {
        diameter < look.starBelow -> FlakeForm.Star
        diameter < look.plateBelow -> if (index % 2 == 0) FlakeForm.Star else FlakeForm.Plate
        else -> FlakeForm.Dendrite
    }

private fun flakeArt(form: FlakeForm, color: Color): ImageVector =
    vectorArt(form.name, FLAKE_VIEWPORT) {
        val fill = SolidColor(color)
        when (form) {
            FlakeForm.Star -> star(fill)
            FlakeForm.Plate -> plate(fill)
            FlakeForm.Dendrite -> dendrite(fill)
        }
    }

// The shapes in the order of the approved SVG, so the overlaps paint as they were drawn there; solid, without the SVG's
// centre holes (owner 2026-12-18: no hollow flakes).
private fun ImageVector.Builder.star(fill: Brush) {
    filled(
        "M50 2 L58 36.14 L91.57 26 L66 50 L91.57 74 L58 63.86 L50 98 L42 63.86 L8.43 74 L34 50 L8.43 26 L42 36.14 Z",
        fill,
    )
}

private fun ImageVector.Builder.plate(fill: Brush) {
    filled("M50 17 L78.58 33.5 L78.58 66.5 L50 83 L21.42 66.5 L21.42 33.5 Z", fill)
    filled("M47.4 37 L47.4 25 L52.6 25 L52.6 37 Z", fill)
    filled("M50 22 L44.5 13 L50 2 L55.5 13 Z", fill)
    filled("M59.96 41.25 L70.35 35.25 L72.95 39.75 L62.56 45.75 Z", fill)
    filled("M74.25 36 L79.29 26.74 L91.57 26 L84.79 36.26 Z", fill)
    filled("M62.56 54.25 L72.95 60.25 L70.35 64.75 L59.96 58.75 Z", fill)
    filled("M74.25 64 L84.79 63.74 L91.57 74 L79.29 73.26 Z", fill)
    filled("M52.6 63 L52.6 75 L47.4 75 L47.4 63 Z", fill)
    filled("M50 78 L55.5 87 L50 98 L44.5 87 Z", fill)
    filled("M40.04 58.75 L29.65 64.75 L27.05 60.25 L37.44 54.25 Z", fill)
    filled("M25.75 64 L20.71 73.26 L8.43 74 L15.21 63.74 Z", fill)
    filled("M37.44 45.75 L27.05 39.75 L29.65 35.25 L40.04 41.25 Z", fill)
    filled("M25.75 36 L15.21 36.26 L8.43 26 L20.71 26.74 Z", fill)
}

private fun ImageVector.Builder.dendrite(fill: Brush) {
    filled("M45.4 41 L45.4 14 L54.6 14 L54.6 41 Z", fill)
    filled("M50 18 L43 10 L50 1 L57 10 Z", fill)
    filled("M51.8 31.88 L38.81 24.38 L33.27 25.34 L35.21 30.62 L48.2 38.12 Z", fill)
    filled("M51.8 38.12 L64.79 30.62 L66.73 25.34 L61.19 24.38 L48.2 31.88 Z", fill)
    filled("M51.8 20.88 L42.27 15.38 L36.73 16.34 L38.67 21.62 L48.2 27.12 Z", fill)
    filled("M51.8 27.12 L61.33 21.62 L63.27 16.34 L57.73 15.38 L48.2 20.88 Z", fill)
    filled("M55.49 41.52 L78.88 28.02 L83.48 35.98 L60.09 49.48 Z", fill)
    filled("M77.71 34 L81.14 23.94 L92.44 25.5 L88.14 36.06 Z", fill)
    filled("M66.59 42.5 L66.59 27.5 L62.99 23.18 L59.39 27.5 L59.39 42.5 Z", fill)
    filled("M61.19 45.62 L74.18 53.12 L79.72 52.16 L77.78 46.88 L64.79 39.38 Z", fill)
    filled("M76.12 37 L76.12 26 L72.52 21.68 L68.92 26 L68.92 37 Z", fill)
    filled("M70.72 40.12 L80.24 45.62 L85.78 44.66 L83.84 39.38 L74.32 33.88 Z", fill)
    filled("M60.09 50.52 L83.48 64.02 L78.88 71.98 L55.49 58.48 Z", fill)
    filled("M77.71 66 L88.14 63.94 L92.44 74.5 L81.14 76.06 Z", fill)
    filled("M64.79 60.62 L77.78 53.12 L79.72 47.84 L74.18 46.88 L61.19 54.38 Z", fill)
    filled("M59.39 57.5 L59.39 72.5 L62.99 76.82 L66.59 72.5 L66.59 57.5 Z", fill)
    filled("M74.32 66.12 L83.84 60.62 L85.78 55.34 L80.24 54.38 L70.72 59.88 Z", fill)
    filled("M68.92 63 L68.92 74 L72.52 78.32 L76.12 74 L76.12 63 Z", fill)
    filled("M54.6 59 L54.6 86 L45.4 86 L45.4 59 Z", fill)
    filled("M50 82 L57 90 L50 99 L43 90 Z", fill)
    filled("M48.2 68.12 L61.19 75.62 L66.73 74.66 L64.79 69.38 L51.8 61.88 Z", fill)
    filled("M48.2 61.88 L35.21 69.38 L33.27 74.66 L38.81 75.62 L51.8 68.12 Z", fill)
    filled("M48.2 79.12 L57.73 84.62 L63.27 83.66 L61.33 78.38 L51.8 72.88 Z", fill)
    filled("M48.2 72.88 L38.67 78.38 L36.73 83.66 L42.27 84.62 L51.8 79.12 Z", fill)
    filled("M44.51 58.48 L21.12 71.98 L16.52 64.02 L39.91 50.52 Z", fill)
    filled("M22.29 66 L18.86 76.06 L7.56 74.5 L11.86 63.94 Z", fill)
    filled("M33.41 57.5 L33.41 72.5 L37.01 76.82 L40.61 72.5 L40.61 57.5 Z", fill)
    filled("M38.81 54.38 L25.82 46.88 L20.28 47.84 L22.22 53.12 L35.21 60.62 Z", fill)
    filled("M23.88 63 L23.88 74 L27.48 78.32 L31.08 74 L31.08 63 Z", fill)
    filled("M29.28 59.88 L19.76 54.38 L14.22 55.34 L16.16 60.62 L25.68 66.12 Z", fill)
    filled("M39.91 49.48 L16.52 35.98 L21.12 28.02 L44.51 41.52 Z", fill)
    filled("M22.29 34 L11.86 36.06 L7.56 25.5 L18.86 23.94 Z", fill)
    filled("M35.21 39.38 L22.22 46.88 L20.28 52.16 L25.82 53.12 L38.81 45.62 Z", fill)
    filled("M40.61 42.5 L40.61 27.5 L37.01 23.18 L33.41 27.5 L33.41 42.5 Z", fill)
    filled("M25.68 33.88 L16.16 39.38 L14.22 44.66 L19.76 45.62 L29.28 40.12 Z", fill)
    filled("M31.08 37 L31.08 26 L27.48 21.68 L23.88 26 L23.88 37 Z", fill)
    filled("M50 37 L61.26 43.5 L61.26 56.5 L50 63 L38.74 56.5 L38.74 43.5 Z", fill)
}
