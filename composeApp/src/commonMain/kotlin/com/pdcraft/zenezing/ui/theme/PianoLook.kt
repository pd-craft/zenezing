package com.pdcraft.zenezing.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp

/** The piano keys' look in one theme: the faces, the edge, the note names, the lit face and the key shape. */
@Suppress("LongParameterList") // Flat immutable look record, read once per layout and draw.
class PianoLook(
    val whiteFace: Color,
    /** The C keys' face; a C also has its place among the black keys and a bold note name, so it is not marked by colour alone. */
    val cFace: Color,
    val blackFace: Color,
    /** The outline round every key, [edgeWidth] wide. */
    val edge: Color,
    val whiteLabel: Color,
    val blackLabel: Color,
    /** The face of a touched key; a harder touch lights it brighter, from [softestLit] of it for the softest. */
    val lit: Color,
    val softestLit: Float,
    val edgeWidth: Dp,
    /** From a note name to its key's bottom edge. */
    val labelInset: Dp,
    val corner: Dp,
    /** The space between two keys, drawn as an inset of each key. */
    val gap: Dp,
    /** The longest a key may be; the bottom of a key is its loudest end. */
    val longestKey: Dp,
)
