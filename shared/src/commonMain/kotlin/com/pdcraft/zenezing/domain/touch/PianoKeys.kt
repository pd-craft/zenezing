package com.pdcraft.zenezing.domain.touch

import com.pdcraft.zenezing.domain.pitch.PadNoteRole
import com.pdcraft.zenezing.domain.pitch.padNoteRole

/** The whole piano: three octaves from C3, each key a pad of its own. */
internal const val PIANO_KEY_COUNT = 36

private const val WIDE_KEYS = 25
private const val KEYS_PER_HALF_ROW = PIANO_KEY_COUNT / 2
private const val KIT_KEYS = PadConfig.ROWS * PadConfig.COLUMNS

/** The upper row's first pad: an octave above the lower row's, so its first keys repeat the lower row's last ones. */
private const val UPPER_ROW_FIRST_PAD = 12

/** Half a black key's width over a white key's. */
private const val HALF_BLACK_WIDTH = 0.31f

/**
 * The piano's keys on a [width] × [height] canvas, in canvas pixels; the black keys take [blackShare] of a row's height from its top.
 * Keys count row by row from the top, each row from its left, and every row starts at a C; a kit's keys are all white. The keys tile
 * the canvas: a gap between them is only drawn. Made once per size or change of what is shown; its functions allocate nothing.
 */
class PianoKeys(val shown: PianoShown, val width: Float, val height: Float, blackShare: Float) : TouchField {
    val rowCount: Int = if (shown == PianoShown.TwoRows) 2 else 1

    private val keysPerRow: Int =
        when (shown) {
            PianoShown.Wide -> WIDE_KEYS
            PianoShown.Dense -> PIANO_KEY_COUNT
            PianoShown.TwoRows -> KEYS_PER_HALF_ROW
            PianoShown.Kit -> KIT_KEYS
        }

    val keyCount: Int = rowCount * keysPerRow

    // A slot is a key's place in its row, which counts semitones from a C.
    private val blackSlots = BooleanArray(keysPerRow) { shown != PianoShown.Kit && padNoteRole(it) == PadNoteRole.Accidental }
    private val whiteSlots: IntArray = blackSlots.indices.filter { !blackSlots[it] }.toIntArray()
    private val whitesBefore = IntArray(keysPerRow) { slot -> whiteSlots.count { it < slot } }

    private val rowHeight = height / rowCount
    private val whiteWidth = width / whiteSlots.size
    private val blackHeight = if (shown == PianoShown.Kit) 0f else rowHeight * blackShare

    override fun keyAt(x: Float, y: Float): Int {
        val inside = x >= 0f && x <= width && y >= 0f && y <= height
        if (!inside) return NO_KEY
        val row = cellAt(y, rowHeight, rowCount)
        val white = cellAt(x, whiteWidth, whiteSlots.size)
        val whiteSlot = whiteSlots[white]
        val across = x / whiteWidth - white
        val slot =
            when {
                y - row * rowHeight >= blackHeight -> whiteSlot
                across < HALF_BLACK_WIDTH && isBlackSlot(whiteSlot - 1) -> whiteSlot - 1
                across > 1f - HALF_BLACK_WIDTH && isBlackSlot(whiteSlot + 1) -> whiteSlot + 1
                else -> whiteSlot
            }
        return row * keysPerRow + slot
    }

    override fun padOf(key: Int): PadIndex =
        when {
            shown != PianoShown.TwoRows -> PadIndex(key)
            key < keysPerRow -> PadIndex(key + UPPER_ROW_FIRST_PAD)
            else -> PadIndex(key - keysPerRow)
        }

    /** A piano key is the loudest at its bottom: a white key over its part below the black keys, a black key over its whole length. */
    override fun heightAt(key: Int, y: Float): Float {
        val length = strengthLength(key)
        return if (length > 0f) 1f - HitStrength.padHeightFraction(y = y, padTop = strengthTop(key), padSide = length) else 1f
    }

    fun isBlack(key: Int): Boolean = blackSlots[key % keysPerRow]

    fun left(key: Int): Float {
        val whiteLeft = whitesBefore[key % keysPerRow] * whiteWidth
        return if (isBlack(key)) whiteLeft - HALF_BLACK_WIDTH * whiteWidth else whiteLeft
    }

    fun top(key: Int): Float = key / keysPerRow * rowHeight

    fun keyWidth(key: Int): Float = if (isBlack(key)) 2f * HALF_BLACK_WIDTH * whiteWidth else whiteWidth

    fun keyHeight(key: Int): Float = if (isBlack(key)) blackHeight else rowHeight

    /** With [tapY] a point where only [key] plays, in the middle of its strength range. */
    fun tapX(key: Int): Float = left(key) + keyWidth(key) / 2f

    fun tapY(key: Int): Float = strengthTop(key) + strengthLength(key) / 2f

    private fun strengthTop(key: Int): Float = if (isBlack(key)) top(key) else top(key) + blackHeight

    private fun strengthLength(key: Int): Float = if (isBlack(key)) blackHeight else rowHeight - blackHeight

    private fun isBlackSlot(slot: Int): Boolean = slot >= 0 && slot < keysPerRow && blackSlots[slot]

    // The canvas's far edge belongs to the last cell; a canvas of no size gives 0 / 0, whose NaN counts as cell 0.
    private fun cellAt(coord: Float, cellSize: Float, count: Int): Int = minOf((coord / cellSize).toInt(), count - 1)
}
