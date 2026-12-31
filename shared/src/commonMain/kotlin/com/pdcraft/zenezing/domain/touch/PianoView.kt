package com.pdcraft.zenezing.domain.touch

import com.pdcraft.zenezing.domain.wire.WireKeyed

private const val BLACK_SHARE_FULL = 0.6f
private const val BLACK_SHARE_HALF_HEIGHT = 0.5f

/** The piano view the player chose, in the order its button steps through. [wireKey] is the persisted name: never renamed. */
enum class PianoView(override val wireKey: String) : WireKeyed {
    /** Two octaves of wide keys. */
    Wide("wide"),

    /** Three octaves of narrow keys. */
    Dense("dense"),

    /** Two rows of an octave and a half each, the higher one above. */
    TwoRows("two_rows"),
    ;

    /** The view the button goes to from this one; the last goes back to the first. */
    fun next(): PianoView = entries[(ordinal + 1) % entries.size]
}

/** The keys on screen: a [PianoView]'s, or a kit's nine. */
enum class PianoShown { Wide, Dense, TwoRows, Kit }

/** The rows of keys, one above the other. */
val PianoShown.rows: Int
    get() =
        when (this) {
            PianoShown.TwoRows -> 2
            PianoShown.Wide, PianoShown.Dense, PianoShown.Kit -> 1
        }

/** What the piano shows for the chosen [view]: a kit (not [pitched]) its own keys; two rows turn dense while [viewOpen] (Quick or Pro). */
fun pianoShown(view: PianoView, viewOpen: Boolean, pitched: Boolean): PianoShown =
    when {
        !pitched -> PianoShown.Kit
        view == PianoView.Wide -> PianoShown.Wide
        view == PianoView.Dense || viewOpen -> PianoShown.Dense
        else -> PianoShown.TwoRows
    }

/** The black keys' length over the white keys': smaller where a row has only half the height, so the white keys keep a free part. */
fun pianoBlackShare(shown: PianoShown, viewOpen: Boolean): Float =
    if (viewOpen || shown == PianoShown.TwoRows) BLACK_SHARE_HALF_HEIGHT else BLACK_SHARE_FULL
