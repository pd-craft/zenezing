package com.pdcraft.zenezing.domain.gesture

/** The four macros, the same in every Sound; [key] is the persisted name (presets) and the string resource key, never renamed. */
enum class Macro(val key: String) {
    Space("space"),
    Magic("magic"),
    Crunch("crunch"),
    Tone("tone"),
}

/** How a macro moves its row from the base: up to the row's maximum, or the Filter cutoff's logarithmic sweep down to its minimum. */
enum class MacroSweep { Raise, CutoffLower }

/** The macro that moves a catalogue row: a [MacroLink], or [None]. */
sealed interface RowMacro {
    data object None : RowMacro
}

/** A catalogue row's macro: [amount] (0..1) scales the macro's level before the sweep (start values; wave 20 tunes them). */
data class MacroLink(val macro: Macro, val sweep: MacroSweep, val amount: Float = 1f) : RowMacro

/** Each macro's saved position in the Sound, 0..1; the level a slide moves from. */
data class MacroPositions(
    val space: Float = 0f,
    val magic: Float = 0f,
    val crunch: Float = 0f,
    val tone: Float = 0f,
) {
    init {
        require(space == clamp(space) && magic == clamp(magic) && crunch == clamp(crunch) && tone == clamp(tone)) {
            "macro position out of range: $this"
        }
    }

    fun of(macro: Macro): Float =
        when (macro) {
            Macro.Space -> space
            Macro.Magic -> magic
            Macro.Crunch -> crunch
            Macro.Tone -> tone
        }

    fun with(macro: Macro, position: Float): MacroPositions =
        when (macro) {
            Macro.Space -> copy(space = position)
            Macro.Magic -> copy(magic = position)
            Macro.Crunch -> copy(crunch = position)
            Macro.Tone -> copy(tone = position)
        }

    companion object {
        /** [position] within 0..1; the caller refuses NaN and infinities first. */
        fun clamp(position: Float): Float = position.coerceIn(0f, 1f)
    }
}
