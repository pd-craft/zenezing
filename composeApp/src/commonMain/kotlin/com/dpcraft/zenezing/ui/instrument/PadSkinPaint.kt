package com.dpcraft.zenezing.ui.instrument

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import com.dpcraft.zenezing.ui.theme.PadSkinLook
import kotlin.math.hypot

/** A skinned pad's paints, made once per layout from its pitch class: face, top band, corner shade, rim and label colours. */
internal class PadSkinPaint(
    val face: Brush,
    val highlight: Brush,
    val shade: Brush,
    val rim: Color,
    val label: Color,
)

/**
 * [pad]'s paints in [look] for its note [midi] (none: a natural's skin by its place), over its cell of
 * [width] × [height] centred on ([centreX], [centreY]); [root] takes the root rim.
 */
@Suppress("LongParameterList") // The pad's cell and note, flat: made once per layout.
internal fun padSkinPaint(
    look: PadSkinLook,
    pad: Int,
    midi: Int,
    root: Boolean,
    centreX: Float,
    centreY: Float,
    width: Float,
    height: Float,
): PadSkinPaint {
    val skin = look.skins[padPitchClass(pad, midi)]
    val top = centreY - height / 2f
    val faceCentre = Offset(centreX, top + height * look.faceCentreY)
    val shadeCentre = Offset(centreX, top + height * look.shadeCentreY)
    // CSS farthest-corner: the bottom corners are the farthest from both centres.
    val faceRadius = hypot(width / 2f, height * (1f - look.faceCentreY)).coerceAtLeast(1f)
    val shadeRadius = hypot(width / 2f, height * (1f - look.shadeCentreY)).coerceAtLeast(1f)
    return PadSkinPaint(
        face = Brush.radialGradient(0f to skin.glow, look.faceStop to skin.face, center = faceCentre, radius = faceRadius),
        highlight =
            Brush.verticalGradient(
                0f to look.highlight,
                look.highlightEnd to look.highlight.copy(alpha = 0f),
                startY = top,
                endY = top + height,
            ),
        shade =
            Brush.radialGradient(
                look.shadeStart to look.shade.copy(alpha = 0f),
                1f to look.shade,
                center = shadeCentre,
                radius = shadeRadius,
            ),
        rim = if (root) look.rootRim else look.rim,
        label = skin.label,
    )
}

/** A skinned pad: its face, top band and corner shade filling [outline], and its rim when [rim] is given. Allocates nothing. */
internal fun DrawScope.drawSkinnedPad(outline: Path, paint: PadSkinPaint, rim: Stroke?) {
    drawPath(outline, paint.face)
    drawPath(outline, paint.highlight)
    drawPath(outline, paint.shade)
    if (rim != null) drawPath(outline, paint.rim, style = rim)
}
