package com.pdcraft.zenezing.ui.markers

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionOnScreen

// The `ZENEZING ui:` log lines (tag ZENEZING, debug and measure builds), read by the latency take tool, so their words, keys and order are
// a format; numbers are plain Kotlin Float/Int text (no locale). Lines:
//   ZENEZING ui: grid x=<px> y=<px> w=<px> h=<px> side=<px> centres=<x0>:<y0>;...;<xN>:<yN>
//     pad canvas on the screen (x, y, w, h: screen pixels, the space `input tap` takes), the side of each square pad and the pad
//     centres (row-major, one per pad, canvas pixels); written when the canvas is placed and whenever one of these values changes.
//     The piano canvas: side = a white key's width, centres = per key (row by row from the top, each from the left) a point where only
//     that key plays, in the middle of its strength range, whose loudest end is the bottom
//   ZENEZING ui: instrument showing=<0|1>   1 = the pad canvas is the top layer (no layer, pop-up or full-screen Quick or Pro view over it)
//   ZENEZING ui: focus=<0|1>                the window gained or lost focus (a keyguard or a system dialog takes it)
//   ZENEZING ui: target name=<name> x=<px> y=<px> w=<px> h=<px>
//     an element the take taps: x, y = its top-left on the screen, w, h = its size (screen pixels); written when the element is
//     placed and again when the line changes; a new composition writes again. Names (string-bound, the take taps them):
//     instrumentRow = the Pro Instrument row (opens the picker); bankRow.<bank id> = a row of the picker; viewStage, viewQuick, viewPro =
//     the segments of the header's view switch; padLayoutButton = the pad layout button; settingsButton = the Settings gear;
//     presetButton<index> = a favourite button (0-based); slider.<catalogue key> = an FX list slider (the whole slider, its track spans
//     its width); settingsShowPro = the Show Pro switch in Settings; padLayoutRow.<wire key> = a row of the pad layout button's menu,
//     a 3 x 3 layout's an item of the 3 x 3 row's drop-down (grid_3x3: the row, and its item while the drop-down is open);
//     padLayoutScale = that drop-down
//   ZENEZING ui: gesture drift dx=<dp> dy=<dp>
//     at the gesture finger's lift: its largest offset from its hit point on each axis (dp); sets the slide's dead zone

/** Writes one diagnostic line to the log; the app root gets null in release builds, so nothing is built or written there. */
@Suppress("MatchingDeclarationName") // UiMarkers.kt groups the small UI diagnostic marker types and helpers.
fun interface UiLog {
    fun write(line: String)
}

/** Writes a line when it differs from the last one; one per placed element (a new composition writes again). Main thread only. */
class UiLineWriter(private val uiLog: UiLog) {
    private var last = ""

    fun write(line: String) {
        if (line == last) return
        uiLog.write(line)
        last = line
    }
}

/** The line writer of a composed element; null without a log (release builds). */
@Composable
fun rememberUiLineWriter(uiLog: UiLog?): UiLineWriter? = remember(uiLog) { uiLog?.let(::UiLineWriter) }

/** Writes the target line [name] when the element is placed; the modifier is unchanged without a [line] writer. */
fun Modifier.uiTarget(line: UiLineWriter?, name: String): Modifier =
    if (line == null) {
        this
    } else {
        onGloballyPositioned {
            val at = it.positionOnScreen()
            line.write(targetMarker(name, at.x, at.y, it.size.width, it.size.height))
        }
    }

/** The grid line of a canvas at ([screenX], [screenY]) with [count] pads or keys, the point of each from [x] and [y]. Cold path. */
@Suppress("LongParameterList") // The line's fields.
fun gridLineMarker(
    screenX: Float,
    screenY: Float,
    width: Float,
    height: Float,
    side: Float,
    count: Int,
    x: (Int) -> Float,
    y: (Int) -> Float,
): String =
    buildString {
        append("ZENEZING ui: grid x=").append(screenX).append(" y=").append(screenY)
        append(" w=").append(width).append(" h=").append(height)
        append(" side=").append(side)
        append(" centres=")
        for (i in 0 until count) {
            if (i > 0) append(';')
            append(x(i)).append(':').append(y(i))
        }
    }

fun targetMarker(name: String, screenX: Float, screenY: Float, width: Int, height: Int): String =
    "ZENEZING ui: target name=$name x=$screenX y=$screenY w=$width h=$height"

fun instrumentMarker(showing: Boolean): String = "ZENEZING ui: instrument showing=${flag(showing)}"

fun gestureDriftMarker(dxDp: Float, dyDp: Float): String = "ZENEZING ui: gesture drift dx=$dxDp dy=$dyDp"

fun focusMarker(focused: Boolean): String = "ZENEZING ui: focus=${flag(focused)}"

private fun flag(on: Boolean): Int = if (on) 1 else 0
