package com.pdcraft.zenezing.domain.touch

/** How a pad layout's pads tile its area. */
enum class PadTiling {
    /** Rectangular cells in rows. */
    Rect,

    /** Pointy-top hexagons in rows; a shorter row sits half a cell in from both sides. */
    HexPointy,

    /** Flat-top hexagons in columns; a shorter column sits half a cell in from top and bottom. */
    HexFlat,
}

/**
 * The pad layouts the player switches between. [lines] holds the pads per line: a line is a row, top to bottom, for [PadTiling.Rect]
 * and [PadTiling.HexPointy], a column, left to right, for [PadTiling.HexFlat]. Pad indices run line by line, a row from its left, a
 * column from its top. [wireKey] is the persisted name (DataStore `pad_layout`): never renamed.
 */
@Suppress("MagicNumber") // The pads per line are each layout's own definition, named by its entry.
enum class PadLayoutMode(val wireKey: String, val tiling: PadTiling, val lines: List<Int>) {
    Grid3x3("grid_3x3", PadTiling.Rect, List(PadConfig.ROWS) { PadConfig.COLUMNS }),
    Major15("major_15", PadTiling.Rect, listOf(5, 5, 5)),
    WickiCompact("wicki_compact", PadTiling.HexPointy, listOf(4, 3, 4, 3, 4)),
    WickiFull("wicki_full", PadTiling.HexPointy, listOf(7, 6, 7, 6, 7)),
    HarmonicCompact("harmonic_compact", PadTiling.HexFlat, listOf(4, 3, 4, 3, 4)),
    HarmonicFull("harmonic_full", PadTiling.HexFlat, listOf(5, 4, 5, 4, 5, 4, 5)),
    ;

    val padCount: Int = lines.sum()

    /** The middle line's middle pad (of an even line, the lower index): the preview notes play it. Cold path. */
    val centrePad: PadIndex
        get() {
            val line = lines.size / 2
            var first = 0
            for (before in 0 until line) first += lines[before]
            return PadIndex(first + (lines[line] - 1) / 2)
        }

    /** The line [pad] sits on. Cold path. */
    fun lineOf(pad: Int): Int {
        var first = 0
        for (line in lines.indices) {
            if (pad < first + lines[line]) return line
            first += lines[line]
        }
        error("ZENEZING pads: pad $pad of $padCount in $name")
    }

    /** [pad]'s place on its line, from 0. Cold path. */
    fun slotOf(pad: Int): Int {
        var first = 0
        for (line in 0 until lineOf(pad)) first += lines[line]
        return pad - first
    }

    companion object {
        /** The layout persisted as [wireKey]; [Grid3x3] for a missing or unknown key. */
        fun fromWireKey(wireKey: String?): PadLayoutMode = entries.firstOrNull { it.wireKey == wireKey } ?: Grid3x3
    }
}
