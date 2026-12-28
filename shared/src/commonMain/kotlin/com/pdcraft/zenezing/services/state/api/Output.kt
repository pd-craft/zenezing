package com.pdcraft.zenezing.services.state.api

import com.pdcraft.zenezing.domain.catalogue.Effect
import com.pdcraft.zenezing.domain.catalogue.ParameterId
import com.pdcraft.zenezing.domain.catalogue.ParameterRow
import com.pdcraft.zenezing.domain.catalogue.RowSwitch
import com.pdcraft.zenezing.domain.catalogue.fromNormalised
import com.pdcraft.zenezing.domain.catalogue.macroPush
import com.pdcraft.zenezing.domain.catalogue.toNormalised
import com.pdcraft.zenezing.domain.gesture.GestureSlot
import com.pdcraft.zenezing.domain.gesture.GestureTarget
import com.pdcraft.zenezing.domain.gesture.Macro
import com.pdcraft.zenezing.domain.gesture.MacroLink
import kotlin.math.abs

/**
 * The value the row sends (one for all pads): its base moved by the modulation along the row's curve, clamped to the row. With no
 * modulation it is the base itself, so a release restores the exact base value (no curve round trip). A gate row at its off value
 * gives its first-on value while another row of its effect is pushed (an Off effect counts as on while pushed, never saved), and so
 * does a row at its off value while the effect it is opened by is on or pushed (Shimmer is heard only through the Reverb).
 */
// Zero allocation: PreNoteFlush can run the sink inside the note-path hot zone.
fun output(state: State, id: ParameterId): Float {
    val row = state.rows[id.index]
    val base = state.base(id)
    val amount = modulation(state, id)
    if (amount != 0f) return row.fromNormalised(row.toNormalised(base) + amount)
    val switch = row.switch
    return if (switch is RowSwitch.OffAt && base == switch.neutral && isOpened(state, row)) switch.firstOn else base
}

/**
 * The row's signed modulation in slider travel: its macro's push at its effect's macro strength (the only source of a row in the MVP),
 * 0 when none.
 */
fun modulation(state: State, id: ParameterId): Float {
    val row = state.rows[id.index]
    val link = row.macro
    if (link !is MacroLink) return 0f
    val level = macroLevel(state, link.macro) * link.amount
    return row.macroPush(state.base(id), level, link.sweep, state.macroStrengths.scale(row.effect))
}

/** The macro's level 0..1: its saved position moved by the largest slide aimed at it (travel × Amount), clamped. */
fun macroLevel(state: State, macro: Macro): Float {
    val gesture = state.gesture
    val x = gesture.x
    val y = gesture.y
    val shift = maxOf(macroShift(xSlot(state.gestureSlots, x), macro, x), macroShift(ySlot(state.gestureSlots, y), macro, y))
    val level = state.macros.of(macro) + shift
    return if (level > 1f) 1f else level
}

/** The global pitch bend in semitones: the largest-magnitude slide aimed at Pitch bend (travel × Amount; Reverse bends down). */
fun bendSemitones(state: State): Float {
    val x = state.gesture.x
    val y = state.gesture.y
    val bendX = bend(xSlot(state.gestureSlots, x), x)
    val bendY = bend(ySlot(state.gestureSlots, y), y)
    return if (abs(bendY) > abs(bendX)) bendY else bendX
}

/** True while a row of [effect] has modulation (the Effect off rule). */
fun isPushed(state: State, effect: Effect): Boolean {
    for (index in 0 until state.rows.size) {
        if (state.rows[index].effect == effect && modulation(state, ParameterId(index)) != 0f) return true
    }
    return false
}

/** True while a row of [effect] sounds away from its base (a slide, or an opening effect on): its card shows a live mark (never saved). */
fun isSounding(state: State, effect: Effect): Boolean {
    for (index in 0 until state.rows.size) {
        val id = ParameterId(index)
        if (state.rows[index].effect == effect && output(state, id) != state.base(id)) return true
    }
    return false
}

private fun isOpened(state: State, row: ParameterRow): Boolean {
    val openedBy = row.openedBy
    return (row.gate && isPushed(state, row.effect)) ||
        (openedBy is Effect && (isEffectOn(state, openedBy) || isPushed(state, openedBy)))
}

private fun macroShift(slot: GestureSlot, macro: Macro, lane: Float): Float {
    val target = slot.target
    return if (target is GestureTarget.MacroTarget && target.macro == macro) abs(lane) * slot.scale else 0f
}

private fun bend(slot: GestureSlot, lane: Float): Float {
    val target = slot.target
    if (target !is GestureTarget.PitchBend) return 0f
    val semitones = abs(lane) * slot.scale
    return if (target.reverse) -semitones else semitones
}
