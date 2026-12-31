package com.pdcraft.zenezing.ui.instrument

import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import com.pdcraft.zenezing.domain.touch.GridHitTest
import com.pdcraft.zenezing.domain.touch.HitStrength
import com.pdcraft.zenezing.domain.touch.NO_KEY
import com.pdcraft.zenezing.domain.touch.PadIndex
import com.pdcraft.zenezing.domain.touch.TouchField

/** Fingers the pointer table holds; a finger beyond them still plays its pad. */
internal const val POINTER_SLOTS = 10

/**
 * Primitive-returning provider for the packed velocity range and layer starts ([HitStrength.packVelocityRange] `or`
 * [HitStrength.packLayerStarts]) on the note hot path: one read per hit, no `() -> Int` boxing.
 */
internal fun interface VelocityRangeProvider {
    fun packedRange(): Int
}

/** Primitive-returning provider for the Input Volume's packed dB ends ([HitStrength.packDbRange]) on the note hot path (no boxing). */
internal fun interface VolumeRangeProvider {
    fun packedDb(): Int
}

/** A new finger down on a pad; called on the note path, so every parameter is primitive (no boxing) and the implementation is made once. */
internal fun interface PadDownListener {
    /**
     * [pad] hit with [strength] (1–127, from the touch's [heightFraction]: 0 = the loudest end, 1 = the softest, as
     * [TouchField.heightAt] gives it), giving [layer] and [gain]; [eventTimeNanos] = the touch's event time. Returns whether a note
     * played (false while no bank is ready): only a played hit flashes.
     */
    @Suppress("LongParameterList") // Note hot path: flat primitives avoid allocating a parameter holder on touch-down.
    fun onPadDown(pad: PadIndex, strength: Int, layer: Int, gain: Float, heightFraction: Float, eventTimeNanos: Long): Boolean
}

/** A hit that played, after its note's queue push: outside the note path's hot zone, so what it starts may allocate. */
internal fun interface PlayedHitListener {
    fun onPlayed(key: Int, pad: PadIndex, strength: Int, eventTimeNanos: Long)
}

/**
 * A touch canvas's slide events; every position is in dp within the canvas, so a slide holds only while its canvas stays in place: who
 * places the canvas ends the slide when it moves. Main thread, outside the note path's hot zone.
 */
internal interface GestureListener {
    /** A finger hit a pad (after its note): it becomes the gesture finger when none is live (the store decides). */
    fun onGestureStart(pointerId: Long, xDp: Float, yDp: Float)

    /** The live gesture finger moved. */
    fun onGestureMove(pointerId: Long, xDp: Float, yDp: Float)

    /** A finger lifted or was cancelled at ([xDp], [yDp]); the store ignores any but the gesture finger. */
    fun onGestureEnd(pointerId: Long, xDp: Float, yDp: Float)
}

/** The live gesture as the canvas routes and draws it: its finger, hit point (dp) and lanes (−1..1, X + right, Y + up). */
internal data class GestureView(val pointerId: Long, val hitXDp: Float, val hitYDp: Float, val x: Float, val y: Float)

/**
 * A new finger on [field]: hit test → strength → [onPadDown] (noteOn, queue push) with nothing allocated, then the finger goes into
 * [pointers] and a played hit to [onPlayed]. Made once per field, never per touch. Main thread only.
 */
@Suppress("LongParameterList") // The note path's fixed parts, handed over once.
internal class PadDowns(
    private val field: TouchField,
    private val pointers: PointerTable,
    private val onPadDown: PadDownListener,
    private val velocityRange: VelocityRangeProvider,
    private val volumeRange: VolumeRangeProvider,
    private val onPlayed: PlayedHitListener,
) {
    /** Finger [pointerId] went down at ([x], [y]) in canvas pixels; outside the canvas it plays nothing and is not held. */
    fun down(pointerId: Long, x: Float, y: Float, eventTimeNanos: Long) {
        val key = field.keyAt(x, y)
        if (key == NO_KEY) return
        val pad = field.padOf(key)
        val heightFraction = field.heightAt(key, y)
        val packedRange = velocityRange.packedRange()
        val strength =
            HitStrength.forTouch(
                heightFraction,
                minVelocity = HitStrength.unpackMinVelocity(packedRange),
                maxVelocity = HitStrength.unpackMaxVelocity(packedRange),
            )
        val played =
            onPadDown.onPadDown(
                pad = pad,
                strength = strength,
                layer = HitStrength.layer(strength, packedRange),
                gain = HitStrength.gain(strength, volumeRange.packedDb()),
                heightFraction = heightFraction,
                eventTimeNanos = eventTimeNanos,
            )
        pointers.add(pointerId, pad)
        if (played) onPlayed.onPlayed(key, pad, strength, eventTimeNanos)
    }
}

/**
 * The one touch loop of a canvas that plays [field]: each new finger goes to [downs]; a hit's finger then slides, its moves and every
 * lift going to [gestures] and the driving finger's place to [trail]. [gesture] is the canvas's view of the live slide. Restarts, letting
 * go of every finger in [pointers], when [downs], [field] or [gestures] changes.
 */
@Suppress("LongParameterList") // The canvas's own parts, handed over once.
internal fun Modifier.padTouch(
    downs: PadDowns,
    field: TouchField,
    pointers: PointerTable,
    gestures: GestureListener,
    gesture: () -> GestureView?,
    trail: MagicTrail,
): Modifier =
    pointerInput(downs, field, gestures) {
        pointers.clear()
        val dpPerPx = 1f / density
        awaitPointerEventScope {
            while (true) {
                val event = awaitPointerEvent()
                val changes = event.changes
                // Every down of the event first: another finger's lift or slide in the same event runs after the notes.
                for (i in 0 until changes.size) {
                    val change = changes[i]
                    if (!change.pressed || change.previousPressed) continue
                    val eventTimeNanos = pointerEventTimeNanos(event, change.uptimeMillis)
                    downs.down(change.id.value, change.position.x, change.position.y, eventTimeNanos)
                }
                for (i in 0 until changes.size) {
                    val change = changes[i]
                    val pointerId = change.id.value
                    val xDp = change.position.x * dpPerPx
                    val yDp = change.position.y * dpPerPx
                    if (!change.pressed) {
                        pointers.remove(pointerId)
                        // Every lift: the canvas's view of the live finger may be a frame old, the store's is not.
                        if (change.previousPressed) gestures.onGestureEnd(pointerId, xDp, yDp)
                    } else if (change.previousPressed) {
                        // The gesture finger's moves, also outside the canvas; a move never plays a note. While no
                        // view is live (the frame after a hit), a pad finger's moves go too: the store drops a stranger's.
                        val live = gesture()
                        val driving = if (live == null) pointers.padOf(pointerId) != GridHitTest.NO_HIT else live.pointerId == pointerId
                        if (driving && change.position != change.previousPosition) {
                            gestures.onGestureMove(pointerId, xDp, yDp)
                            trail.finger(pointerId, change.position.x, change.position.y)
                        }
                    } else if (pointers.padOf(pointerId) != GridHitTest.NO_HIT) {
                        // A finger that hit a pad: the store decides whether it drives the slide.
                        gestures.onGestureStart(pointerId, xDp, yDp)
                    }
                }
            }
        }
    }
