package com.pdcraft.zenezing.domain.gesture

/** A slide direction from the hit point; [key] is the persisted name (presets) and the string resource key, never renamed. */
enum class GestureDirection(val key: String) {
    Up("up"),
    Down("down"),
    Left("left"),
    Right("right"),
}

/** What a direction drives: nothing, one of the macros, or the global pitch bend (one way: [PitchBend.reverse] bends down). */
sealed interface GestureTarget {
    data object Off : GestureTarget

    data class MacroTarget(val macro: Macro) : GestureTarget

    data class PitchBend(val reverse: Boolean) : GestureTarget
}

/** What the lane does when the gesture finger lifts: back to the base at once, a linear glide back, or keep the value. */
sealed interface GestureRelease {
    data object Off : GestureRelease

    /** [ms] within [GestureMath.GLIDE_MIN_MS]..[GestureMath.GLIDE_MAX_MS]. */
    data class Glide(val ms: Int) : GestureRelease {
        init {
            require(ms in GestureMath.GLIDE_MIN_MS..GestureMath.GLIDE_MAX_MS) { "glide out of range: $ms ms" }
        }
    }

    data object Hold : GestureRelease
}

/** One direction's setting: its target, how far full travel moves it ([amount]: percent for a macro, semitones for pitch bend). */
data class GestureSlot(
    val target: GestureTarget = GestureTarget.Off,
    val amount: Float = GestureMath.MACRO_AMOUNT_DEFAULT_PERCENT,
    val release: GestureRelease = GestureRelease.Hold,
) {
    init {
        require(amount == GestureMath.clampAmount(target, amount)) { "amount out of range for $target: $amount" }
    }

    /** Full travel's push as a fraction (a macro's level) or in semitones (pitch bend); 0 with no target. */
    val scale: Float
        get() =
            when (target) {
                GestureTarget.Off -> 0f
                is GestureTarget.MacroTarget -> amount / GestureMath.PERCENT
                is GestureTarget.PitchBend -> amount
            }
}

/** The four directions of a Sound, saved in its preset. */
data class GestureSlots(
    val up: GestureSlot = GestureSlot(),
    val down: GestureSlot = GestureSlot(),
    val left: GestureSlot = GestureSlot(),
    val right: GestureSlot = GestureSlot(),
) {
    fun of(direction: GestureDirection): GestureSlot =
        when (direction) {
            GestureDirection.Up -> up
            GestureDirection.Down -> down
            GestureDirection.Left -> left
            GestureDirection.Right -> right
        }

    fun with(direction: GestureDirection, slot: GestureSlot): GestureSlots =
        when (direction) {
            GestureDirection.Up -> copy(up = slot)
            GestureDirection.Down -> copy(down = slot)
            GestureDirection.Left -> copy(left = slot)
            GestureDirection.Right -> copy(right = slot)
        }

    companion object {
        /** A new Sound, or one saved without directions: every direction Off. */
        val OFF = GestureSlots()

        /** The factory Sounds' start map; a Sound may change a direction (Amount and Release: start values, wave 20 tunes them). */
        val FACTORY =
            GestureSlots(
                up = GestureSlot(GestureTarget.MacroTarget(Macro.Space)),
                down = GestureSlot(GestureTarget.MacroTarget(Macro.Magic)),
                left = GestureSlot(GestureTarget.MacroTarget(Macro.Crunch)),
                right = GestureSlot(GestureTarget.MacroTarget(Macro.Tone)),
            )
    }
}
