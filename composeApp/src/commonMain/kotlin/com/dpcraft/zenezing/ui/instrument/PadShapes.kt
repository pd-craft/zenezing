package com.dpcraft.zenezing.ui.instrument

import androidx.compose.ui.graphics.Path
import com.dpcraft.zenezing.domain.festive.PadForms
import com.dpcraft.zenezing.domain.festive.PadShapeStyle
import com.dpcraft.zenezing.domain.pitch.NO_MIDI
import com.dpcraft.zenezing.domain.pitch.pitchClass

// Unpitched pads take the naturals' forms and skins in turn, by their place.
private val NATURAL_PITCH_CLASSES = intArrayOf(0, 2, 4, 5, 7, 9, 11)

/** [pad]'s pitch class for its form and skin: its note's, or for an unpitched pad ([NO_MIDI]) a natural's by its place. */
internal fun padPitchClass(pad: Int, midi: Int): Int =
    if (midi == NO_MIDI) NATURAL_PITCH_CLASSES[pad % NATURAL_PITCH_CLASSES.size] else pitchClass(midi)

/**
 * The pad canvas's shape drawing for the festive look on one [layout] and [padNotes] (made again when either or the [style] changes):
 * each pad's outlines (square, its form) and preallocated paths for its form (also the form glowing inside the pad, centred like the
 * outline), its held outline and its moving outline; its shape over time is [timeline]'s. A frame rewinds and refills a path,
 * allocating nothing. [square] is the pad's own outline, drawn while its rest step is the square.
 */
// main thread only (touch handler and draw).
@Suppress("LongParameterList") // The layout, the pads' notes and outline, the style and the two inputs the timeline reads.
internal class PadShapes(
    private val layout: PadLayout,
    padNotes: List<Int>,
    private val square: Array<Path>,
    cornerPx: Float,
    style: PadShapeStyle,
    counts: PadHitCounts,
    clocks: PadShapeClocks,
) {
    /** Each pad's envelope and outline level over time. */
    val timeline = PadShapeTimeline(layout.padCount, style, counts, clocks)

    private val halfWidth = layout.padWidth / 2f
    private val halfHeight = layout.padHeight / 2f

    // A form keeps its proportions: it fills the largest square inside the pad (the 15-pad bars stretched it, owner 2026-12-18).
    private val formHalf = minOf(halfWidth, halfHeight)
    private val squareRadii = PadForms.roundedSquare(if (formHalf > 0f) cornerPx / formHalf else 0f)
    private val formRadii =
        Array(layout.padCount) { pad -> PadForms.radii(PadForms.formOf(padPitchClass(pad, padNotes.getOrElse(pad) { NO_MIDI }))) }
    private val scratch = FloatArray(PadForms.RADII)
    private val formPaths = Array(layout.padCount) { Path() }
    private val heldPaths = Array(layout.padCount) { Path() }
    private val movingPaths = Array(layout.padCount) { Path() }

    init {
        for (pad in 0 until layout.padCount) {
            writeOutline(formPaths[pad], formRadii[pad], layout.centreX(pad), layout.centreY(pad), formHalf, formHalf)
        }
    }

    /**
     * A played hit on [pad] after its note, before the canvas restarts its clocks ([PadShapeTimeline.hit]): writes the held outline of
     * every pad that turned. Returns those pads, one bit each.
     */
    fun hit(pad: Int, counts: PadHitCounts): Long {
        val turned = timeline.hit(pad, counts)
        for (other in 0 until layout.padCount) {
            if (turned and (1L shl other) == 0L) continue
            PadForms.morph(squareRadii, formRadii[other], timeline.startLevel(other), scratch)
            writeOutline(heldPaths[other], scratch, layout.centreX(other), layout.centreY(other), halfWidth, halfHeight)
        }
        return turned
    }

    /** [pad]'s outline as last drawn: its moving one when it [moving], else at rest ([held]: at its held outline). */
    fun outline(pad: Int, moving: Boolean, held: Boolean): Path = if (moving) movingPaths[pad] else restOutline(pad, held)

    /** [pad]'s outline at rest: the level its last turn set off from while [held], else its target. */
    fun restOutline(pad: Int, held: Boolean): Path =
        when {
            held -> heldPaths[pad]
            timeline.target(pad) == PadShapeStyle.STEP_SQUARE -> square[pad]
            else -> formPaths[pad]
        }

    /** [pad]'s outline now, written into its moving path: its level's blend of square and form, then toward its form. */
    fun movingOutline(pad: Int): Path {
        PadForms.morph(squareRadii, formRadii[pad], timeline.level(pad), scratch)
        PadForms.morph(scratch, formRadii[pad], timeline.pop(pad), scratch)
        writeOutline(movingPaths[pad], scratch, layout.centreX(pad), layout.centreY(pad), halfWidth, halfHeight)
        return movingPaths[pad]
    }

    /** [pad]'s form glowing inside it: centred, where the outline's form will be. */
    fun emblem(pad: Int): Path = formPaths[pad]
}

/**
 * Writes the outline [radii] ([PadForms] angles, in parts of the half sides) of a pad centred on ([centreX], [centreY]) into [path],
 * rewound first: short curves through the samples' midpoints, so the sampled corners round a little (straight lines at 48 samples
 * looked angular, owner 2026-12-17, P18). Allocates nothing.
 */
@Suppress("LongParameterList") // Flat primitives: called per frame for a springing pad.
internal fun writeOutline(path: Path, radii: FloatArray, centreX: Float, centreY: Float, halfWidth: Float, halfHeight: Float) {
    path.rewind()
    val last = PadForms.RADII - 1
    var prevX = centreX + PadForms.rayX(last) * radii[last] * halfWidth
    var prevY = centreY + PadForms.rayY(last) * radii[last] * halfHeight
    for (i in 0 until PadForms.RADII) {
        val x = centreX + PadForms.rayX(i) * radii[i] * halfWidth
        val y = centreY + PadForms.rayY(i) * radii[i] * halfHeight
        val midX = (prevX + x) / 2f
        val midY = (prevY + y) / 2f
        if (i == 0) path.moveTo(midX, midY) else path.quadraticTo(prevX, prevY, midX, midY)
        prevX = x
        prevY = y
    }
    // The last sample's curve back to the first midpoint.
    val firstX = centreX + PadForms.rayX(0) * radii[0] * halfWidth
    val firstY = centreY + PadForms.rayY(0) * radii[0] * halfHeight
    path.quadraticTo(prevX, prevY, (prevX + firstX) / 2f, (prevY + firstY) / 2f)
    path.close()
}
