package com.pdcraft.zenezing.domain.demo

import com.pdcraft.zenezing.domain.touch.PadConfig
import kotlin.math.abs

/*
 * Demo take file (`zenezing-demo`, version 1): a play the app replays by itself as touches on its own window. UTF-8 text with LF line
 * ends and no BOM; numbers are written with a point and no locale. This comment is the format's one definition.
 *
 *   zenezing-demo 1 [<note>]
 *   <downMs> <finger> <pad> <x> <y> <holdMs> [<moveMs> <dxDp> <dyDp>]...
 *
 * The note, after one space, says what the take is; readers skip it. One touch per line, in the order of their down time:
 * - downMs: ms from the take's start to the finger's down; holdMs: ms from the down to the lift (at least MIN_MS_AFTER_DOWN).
 * - finger: 0 to 9. pad: 0 to 8, the 3 × 3 grid row by row from the top-left pad (the order of PadIndex).
 * - x, y: the down place in the pad as fractions of its width and height, 0 to 1 (0 = its left or top edge).
 * - moves: one group of three fields each, after the down: moveMs ms after the down (MIN_MS_AFTER_DOWN to holdMs, in order), and the
 *   place at that move as dxDp and dyDp, offsets from the down place in dp.
 *
 * Limits: at most MAX_TOUCHES touches and MAX_MOVES_PER_TOUCH moves in a touch; every offset within MAX_OFFSET_DP either way; each
 * touch's lift at or before MAX_TAKE_MS; a finger goes down again only at or after its own last lift.
 * parseDemoTake returns null for a wrong name or version, a line of another shape, a number that is not a plain decimal (NaN, 1f,
 * 1,5), a blank line, and any value outside these limits.
 */

// The file's name and version, which the reader checks.
private const val TAKE_HEADER = "zenezing-demo 1"

/** Most touches in a take: bounds the file's size and the list the player holds; a 60 s take of 30 touches a second is 1,800. */
const val MAX_TOUCHES = 2_000

/** Most moves in one touch: a slide sampled 120 times a second for about 4 s; bounds one line and the player's list. */
const val MAX_MOVES_PER_TOUCH = 500

/** The latest lift in a take, in ms: the demo song is about 20 s, so 60 s leaves room and bounds the replay's clock. */
const val MAX_TAKE_MS = 60_000L

/** The most a move's offset from the down place may be, in dp, either way: a phone is about 400 dp wide, so no slide is that long. */
const val MAX_OFFSET_DP = 1_000f

/** Least ms from a touch's down to its lift and to each move: a finger lifts or moves only after it is down. */
const val MIN_MS_AFTER_DOWN = 1L

/** Fingers a take may use: the ids 0 to 9 of ten fingers. */
const val FINGER_COUNT = 10

private const val PAD_COUNT = PadConfig.ROWS * PadConfig.COLUMNS

// Fields before the moves, and the fields of each move.
private const val TOUCH_FIELDS = 6
private const val MOVE_FIELDS = 3

/** A move of a touch: [atMs] after the down, at [xDp] and [yDp] from the down place. */
data class DemoTakeMove(val atMs: Long, val xDp: Float, val yDp: Float)

/** One finger's touch on the pad grid; the fields and their ranges are the format's (see the file's comment). */
data class DemoTakeTouch(
    val downMs: Long,
    val finger: Int,
    val pad: Int,
    val xFraction: Float,
    val yFraction: Float,
    val holdMs: Long,
    val moves: List<DemoTakeMove>,
)

/** A recorded play: its touches in order of their down time; a take that breaks the format's limits cannot be built. */
data class DemoTake(val touches: List<DemoTakeTouch>) {
    init {
        require(isPlayable(touches))
    }
}

/** Where the 3 × 3 pads stand in the window, in px: each pad's top-left corner, the pads' size, and the density (px per dp). */
data class DemoLayout(
    val padLeftPx: List<Float>,
    val padTopPx: List<Float>,
    val padWidthPx: Float,
    val padHeightPx: Float,
    val pxPerDp: Float,
) {
    init {
        require(padLeftPx.size == PAD_COUNT && padTopPx.size == PAD_COUNT)
    }
}

/** A window move of a touch: at [atMs] after the down, at the window place ([xPx], [yPx]). */
data class DemoWindowMove(val atMs: Long, val xPx: Float, val yPx: Float)

/** A touch in window px, as the player sends it: down at ([xPx], [yPx]) at [downMs], through [moves], up at [liftMs]. */
data class DemoWindowTouch(
    val downMs: Long,
    val finger: Int,
    val xPx: Float,
    val yPx: Float,
    val moves: List<DemoWindowMove>,
    val liftMs: Long,
)

/** The take's text: the header line, then one touch per line. */
fun writeDemoTake(take: DemoTake): String =
    buildString {
        append(TAKE_HEADER).append('\n')
        for (touch in take.touches) {
            append(touch.downMs).append(' ').append(touch.finger).append(' ').append(touch.pad).append(' ')
            append(touch.xFraction).append(' ').append(touch.yFraction).append(' ').append(touch.holdMs)
            for (move in touch.moves) append(' ').append(move.atMs).append(' ').append(move.xDp).append(' ').append(move.yDp)
            append('\n')
        }
    }

/** The take in [text], or null when [text] is refused as the format's comment says; it never throws. */
fun parseDemoTake(text: String): DemoTake? {
    val lines = text.split('\n').let { if (it.last().isEmpty()) it.dropLast(1) else it }
    val header = lines.firstOrNull().orEmpty()
    val touches = if (header == TAKE_HEADER || header.startsWith("$TAKE_HEADER ")) parseTouches(lines.drop(1)) else null
    return touches?.takeIf(::isPlayable)?.let(::DemoTake)
}

/** The take's touches in window px for [layout]: each down place inside its pad, each move as offsets from it in px. */
fun demoTouches(take: DemoTake, layout: DemoLayout): List<DemoWindowTouch> =
    take.touches.map { touch ->
        val xPx = layout.padLeftPx[touch.pad] + touch.xFraction * layout.padWidthPx
        val yPx = layout.padTopPx[touch.pad] + touch.yFraction * layout.padHeightPx
        DemoWindowTouch(
            downMs = touch.downMs,
            finger = touch.finger,
            xPx = xPx,
            yPx = yPx,
            moves = touch.moves.map { move ->
                DemoWindowMove(
                    atMs = move.atMs,
                    xPx = xPx + move.xDp * layout.pxPerDp,
                    yPx = yPx + move.yDp * layout.pxPerDp,
                )
            },
            liftMs = touch.downMs + touch.holdMs,
        )
    }

private fun parseTouches(lines: List<String>): List<DemoTakeTouch>? {
    val touches = lines.mapNotNull(::parseTouch)
    return touches.takeIf { it.size == lines.size }
}

// One guard per field: each refusal reads as its own return.
@Suppress("ReturnCount")
private fun parseTouch(line: String): DemoTakeTouch? {
    val fields = line.split(' ')
    if (fields.size < TOUCH_FIELDS) return null
    // A short last group is a broken move: it parses to nothing, so fewer moves than fields after the head.
    val moves = fields.drop(TOUCH_FIELDS).chunked(MOVE_FIELDS).filter { it.size == MOVE_FIELDS }.mapNotNull(::parseMove)
    if (moves.size * MOVE_FIELDS != fields.size - TOUCH_FIELDS) return null
    // The head's fields, read in the format's order; the size check above makes each next() exist.
    val head = fields.iterator()
    return DemoTakeTouch(
        downMs = wholeLong(head.next()) ?: return null,
        finger = wholeInt(head.next()) ?: return null,
        pad = wholeInt(head.next()) ?: return null,
        xFraction = decimal(head.next()) ?: return null,
        yFraction = decimal(head.next()) ?: return null,
        holdMs = wholeLong(head.next()) ?: return null,
        moves = moves,
    )
}

// Three fields, already counted by parseTouch.
private fun parseMove(fields: List<String>): DemoTakeMove? {
    val atMs = wholeLong(fields[0])
    val xDp = decimal(fields[1])
    val yDp = decimal(fields[2])
    return if (atMs == null || xDp == null || yDp == null) null else DemoTakeMove(atMs = atMs, xDp = xDp, yDp = yDp)
}

// Only what the writer writes: toFloatOrNull also takes NaN, 1f and hex forms, so the characters are checked first.
private fun decimal(token: String): Float? = if (token.all(::isDecimalChar)) token.toFloatOrNull() else null

private fun isDecimalChar(char: Char): Boolean = char in '0'..'9' || char == '.' || char == '-' || char == 'E'

private fun wholeLong(token: String): Long? = if (token.all { it in '0'..'9' }) token.toLongOrNull() else null

private fun wholeInt(token: String): Int? = if (token.all { it in '0'..'9' }) token.toIntOrNull() else null

// The count, the time order and the finger overlap are checked over all touches at once; a value's own range per touch.
internal fun isPlayable(touches: List<DemoTakeTouch>): Boolean =
    touches.size <= MAX_TOUCHES && touches.all(DemoTakeTouch::isInRange) && inOrderWithoutOverlap(touches)

private fun inOrderWithoutOverlap(touches: List<DemoTakeTouch>): Boolean {
    val liftMsByFinger = LongArray(FINGER_COUNT)
    var lastDownMs = 0L
    return touches.all { touch ->
        val free = touch.downMs >= lastDownMs && touch.downMs >= liftMsByFinger[touch.finger]
        lastDownMs = touch.downMs
        liftMsByFinger[touch.finger] = touch.downMs + touch.holdMs
        free
    }
}

// NaN fails every range check, since each is written as "in range", never as "out of range".
private fun DemoTakeTouch.isInRange(): Boolean =
    finger in 0 until FINGER_COUNT && pad in 0 until PAD_COUNT && xFraction in 0f..1f && yFraction in 0f..1f &&
        isTimeInRange() && moves.size <= MAX_MOVES_PER_TOUCH && moves.all { it.isInRange(holdMs) } &&
        moves.zipWithNext().all { (before, after) -> before.atMs <= after.atMs }

private fun DemoTakeTouch.isTimeInRange(): Boolean =
    downMs in 0L..MAX_TAKE_MS && holdMs in MIN_MS_AFTER_DOWN..MAX_TAKE_MS && downMs + holdMs <= MAX_TAKE_MS

private fun DemoTakeMove.isInRange(holdMs: Long): Boolean =
    atMs in MIN_MS_AFTER_DOWN..holdMs && abs(xDp) <= MAX_OFFSET_DP && abs(yDp) <= MAX_OFFSET_DP
