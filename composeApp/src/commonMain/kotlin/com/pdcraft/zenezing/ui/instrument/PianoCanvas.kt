package com.pdcraft.zenezing.ui.instrument

import androidx.compose.foundation.layout.Spacer
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionOnScreen
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntSize
import com.pdcraft.zenezing.domain.gesture.GestureSpan
import com.pdcraft.zenezing.domain.gesture.SlideEffect
import com.pdcraft.zenezing.domain.pitch.NO_MIDI
import com.pdcraft.zenezing.domain.pitch.PadNoteRole
import com.pdcraft.zenezing.domain.pitch.noteName
import com.pdcraft.zenezing.domain.pitch.padNoteRole
import com.pdcraft.zenezing.domain.pitch.pitchName
import com.pdcraft.zenezing.domain.settings.AnimationRate
import com.pdcraft.zenezing.domain.touch.HitStrength
import com.pdcraft.zenezing.domain.touch.PianoKeys
import com.pdcraft.zenezing.domain.touch.PianoShown
import com.pdcraft.zenezing.ui.markers.UiLineWriter
import com.pdcraft.zenezing.ui.markers.UiLog
import com.pdcraft.zenezing.ui.markers.gridLineMarker
import com.pdcraft.zenezing.ui.theme.AppTheme
import com.pdcraft.zenezing.ui.theme.PianoLook

/**
 * The piano canvas: the keys of [shown], their black keys [blackShare] of a row long, drawn and hit through one [PianoKeys]. A key
 * whose pad's note in [padNotes] is a C has the C face; [showNoteLabels] writes each key's note on it. A new finger runs the note
 * path of [padTouch], a played hit lights the touched key's own face, brighter for a stronger hit, and its slide goes to [gestures] and
 * is drawn as on the pads ([gesture], [gestureSpan], [slideEffect]). The light and the slide step on the animation grid at
 * [animationRate]. Reads no store. [uiLog] (debug and measure builds) gets the grid line; [traceFlash] (the trace on) gets each played
 * hit's first drawn light.
 */
@Suppress("LongParameterList") // The canvas's slot values from the screen root.
@Composable
internal fun PianoCanvas(
    onPadDown: PadDownListener,
    traceFlash: FlashFrameWriter?,
    uiLog: UiLog?,
    shown: PianoShown,
    blackShare: Float,
    padNotes: List<Int>,
    showNoteLabels: Boolean,
    velocityRange: VelocityRangeProvider,
    volumeRange: VolumeRangeProvider,
    gestures: GestureListener,
    gesture: () -> GestureView?,
    gestureSpan: GestureSpan,
    animationRate: AnimationRate,
    slideEffect: SlideEffect,
    modifier: Modifier = Modifier,
) {
    val theme = AppTheme.values
    val look = theme.piano
    var size by remember { mutableStateOf(IntSize.Zero) }
    val keys =
        remember(size, shown, blackShare) {
            PianoKeys(shown, width = size.width.toFloat(), height = size.height.toFloat(), blackShare = blackShare)
        }
    val faces = rememberKeyFaces(keys, look, padNotes, showNoteLabels)
    val pointers = remember { PointerTable(POINTER_SLOTS) }
    val lights = rememberKeyLights(keys, theme.motion.padFlashMs, animationRate)
    val slide = rememberSlideOverlay(slideEffect, gesture, animationRate)
    val gridLine = remember(uiLog) { uiLog?.let(::UiLineWriter) }
    val flashTrace = remember(traceFlash) { traceFlash?.let(::FlashFrameTrace) }
    val flashFrames = remember(flashTrace) { flashTrace?.let(::nextFrameTimes) }
    if (flashFrames != null) DisposableEffect(flashFrames) { onDispose { flashFrames.cancel() } }
    val onPlayed =
        remember(lights, flashTrace) {
            PlayedHitListener { key, pad, strength, eventTimeNanos ->
                if (flashTrace != null && flashFrames != null) {
                    flashTrace.hit(pad, eventTimeNanos)
                    flashFrames.request()
                }
                lights.hit(key, strength)
            }
        }
    val downs =
        remember(keys, onPadDown, velocityRange, volumeRange, onPlayed) {
            PadDowns(keys, pointers, onPadDown, velocityRange, volumeRange, onPlayed)
        }
    Spacer(
        modifier
            .onSizeChanged { size = it }
            .pianoGridLine(gridLine, keys)
            .padTouch(downs, keys, pointers, gestures, gesture, slide.trail)
            .drawWithCache {
                val slidePaint = SlidePaint(this, slideEffect, gestureSpan, theme.pad, theme.colors)
                onDrawWithContent {
                    // Reading the lights and the gesture here redraws only this layer; the keys below stay in their layer.
                    drawContent()
                    for (key in 0 until keys.keyCount) {
                        val light = lights.alpha(key, softest = look.softestLit)
                        if (light <= 0f) continue
                        drawKey(faces, key, look.lit, light)
                        flashTrace?.drawn(keys.padOf(key))
                    }
                    drawSlideOverlay(slide, slidePaint)
                }
            }
            // The keys at rest in their own offscreen layer, drawn again only when the size, the view, the notes or the labels change.
            .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
            .drawWithCache {
                onDrawBehind {
                    for (key in 0 until keys.keyCount) drawKey(faces, key, faces.rest(key), alpha = 1f)
                }
            },
    )
}

// Writes the `ZENEZING ui: grid` line of [keys] when the canvas is placed; the modifier is unchanged without a [line] writer.
private fun Modifier.pianoGridLine(line: UiLineWriter?, keys: PianoKeys): Modifier =
    if (line == null) {
        this
    } else {
        onGloballyPositioned {
            val at = it.positionOnScreen()
            line.write(
                gridLineMarker(
                    at.x,
                    at.y,
                    width = keys.width,
                    height = keys.height,
                    side = keys.keyWidth(0),
                    count = keys.keyCount,
                    x = keys::tapX,
                    y = keys::tapY,
                ),
            )
        }
    }

// The light of each touched key: its clock and the strength it shows.
// main thread only (touch handler, frame loop and draw).
private class KeyLights(keyCount: Int, private val clocks: PadHitFrames, private val loop: PadFrameLoop, private val lengthMs: Int) {
    private val strengths = IntArray(keyCount)

    fun hit(key: Int, strength: Int) {
        strengths[key] = strength
        clocks.hit(key, lengthMs)
        loop.wake()
    }

    // How much of the lit face shows on [key] now: from [softest] for the softest hit to 1 for the hardest, fading to 0.
    fun alpha(key: Int, softest: Float): Float {
        val left = 1f - clocks.msSinceHit(key) / lengthMs
        return if (left > 0f) left * (softest + (1f - softest) * strengths[key] / HitStrength.MAX) else 0f
    }
}

// Made again for another view, whose keys have other numbers and another count; the keys' size may change under a running light. Frames
// as the pads' hit clocks, with no pad shapes.
@Composable
private fun rememberKeyLights(keys: PianoKeys, lengthMs: Int, animationRate: AnimationRate): KeyLights {
    val pace = rememberGridPace(animationRate)
    val scope = rememberCoroutineScope()
    return remember(keys.shown, lengthMs) {
        val clocks = PadHitFrames(keys.keyCount)
        KeyLights(keys.keyCount, clocks, PadFrameLoop(scope, clocks, mutableStateOf(PadShapeFrames(0)), pace), lengthMs)
    }
}

// What the keys are drawn with, made with the layout so that a frame allocates nothing.
private class KeyFaces(
    private val keys: PianoKeys,
    val outlines: Array<Path>,
    private val look: PianoLook,
    density: Density,
    padNotes: List<Int>,
    val labels: Array<TextLayoutResult>,
) {
    val edge: Color = look.edge
    val edgeStroke = with(density) { Stroke(look.edgeWidth.toPx()) }
    private val labelInset = with(density) { look.labelInset.toPx() }
    private val isRoot = BooleanArray(keys.keyCount) { padNoteRole(noteOf(keys, it, padNotes)) == PadNoteRole.Root }

    fun rest(key: Int): Color =
        when {
            keys.isBlack(key) -> look.blackFace
            isRoot[key] -> look.cFace
            else -> look.whiteFace
        }

    fun labelColor(key: Int): Color = if (keys.isBlack(key)) look.blackLabel else look.whiteLabel

    fun labelAt(key: Int): Offset {
        val label = labels[key].size
        return Offset(
            x = keys.left(key) + (keys.keyWidth(key) - label.width) / 2f,
            y = keys.top(key) + keys.keyHeight(key) - labelInset - label.height,
        )
    }
}

// The shapes are made again only with the keys' size, view or look; the notes and the names keep them.
@Composable
private fun rememberKeyFaces(keys: PianoKeys, look: PianoLook, padNotes: List<Int>, showNoteLabels: Boolean): KeyFaces {
    val density = LocalDensity.current
    val outlines = remember(keys, look, density) { keyOutlines(keys, look, density) }
    val measurer = rememberTextMeasurer()
    val style = MaterialTheme.typography.labelSmall
    return remember(outlines, padNotes, showNoteLabels, measurer, style) {
        KeyFaces(keys, outlines, look, density, padNotes, keyLabels(keys, padNotes, showNoteLabels, measurer, style))
    }
}

private fun noteOf(keys: PianoKeys, key: Int, padNotes: List<Int>): Int = padNotes.getOrElse(keys.padOf(key).value) { NO_MIDI }

// [key] with its face in [face] at [alpha], its edge and its note name over it.
private fun DrawScope.drawKey(faces: KeyFaces, key: Int, face: Color, alpha: Float) {
    drawPath(faces.outlines[key], face, alpha = alpha)
    drawPath(faces.outlines[key], faces.edge, style = faces.edgeStroke)
    drawText(faces.labels[key], faces.labelColor(key), topLeft = faces.labelAt(key))
}

// The keys' note names, empty where a key has none or they are off. Only a C carries its octave, so that a name fits a narrow
// black key, and it stands out in bold: the C face is not marked by colour alone.
private fun keyLabels(
    keys: PianoKeys,
    padNotes: List<Int>,
    show: Boolean,
    measurer: TextMeasurer,
    style: TextStyle,
): Array<TextLayoutResult> {
    val rootStyle = style.copy(fontWeight = FontWeight.Bold)
    return Array(keys.keyCount) { key ->
        val midi = noteOf(keys, key, padNotes)
        when {
            !show || midi == NO_MIDI -> measurer.measure("", style)
            padNoteRole(midi) == PadNoteRole.Root -> measurer.measure(noteName(midi), rootStyle)
            else -> measurer.measure(pitchName(midi), style)
        }
    }
}

// Each key's visible shape, half the gap inside its cell; a white key leaves out the black keys over it, so its light never spills on
// them.
private fun keyOutlines(keys: PianoKeys, look: PianoLook, density: Density): Array<Path> {
    val corner = with(density) { look.corner.toPx() }
    val inset = with(density) { look.gap.toPx() } / 2f
    return Array(keys.keyCount) { key ->
        val whole = keyShape(keys, key, corner, inset)
        if (keys.isBlack(key)) {
            whole
        } else {
            // Every row begins and ends with a white key, so a black neighbour by number is one by place.
            var visible = whole
            for (other in maxOf(key - 1, 0)..minOf(key + 1, keys.keyCount - 1)) {
                if (keys.isBlack(other)) visible = visible - keyShape(keys, other, corner + 2 * inset, -inset)
            }
            visible
        }
    }
}

// [key]'s cell drawn in by [inset] on every side (out when negative).
private fun keyShape(keys: PianoKeys, key: Int, corner: Float, inset: Float): Path {
    val across = minOf(inset, keys.keyWidth(key) / 2f)
    val along = minOf(inset, keys.keyHeight(key) / 2f)
    val left = keys.left(key)
    val top = keys.top(key)
    return Path().apply {
        addRoundRect(
            RoundRect(
                left = left + across,
                top = top + along,
                right = left + keys.keyWidth(key) - across,
                bottom = top + keys.keyHeight(key) - along,
                cornerRadius = CornerRadius(corner),
            ),
        )
    }
}
