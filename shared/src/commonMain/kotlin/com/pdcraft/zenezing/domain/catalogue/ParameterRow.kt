package com.pdcraft.zenezing.domain.catalogue

import com.pdcraft.zenezing.domain.gesture.Macro
import com.pdcraft.zenezing.domain.gesture.MacroLink
import com.pdcraft.zenezing.domain.gesture.MacroSweep
import com.pdcraft.zenezing.domain.gesture.RowMacro
import com.pdcraft.zenezing.domain.wire.WireKeyed
import kotlin.math.floor
import kotlin.math.ln
import kotlin.math.pow
import kotlin.math.round

private const val CHOICE_ROUND_HALF = 0.5f
private const val TENTH_STEPS_PER_UNIT = 10f

/** The Filter cutoff sweep starts at most here, so a slide from the open end is heard from its start. */
const val CUTOFF_SWEEP_TOP_HZ = 12000f

/** A row's unit; [stepsPerUnit] is the value grid of its display, so a value that shows as the top end is the top end ([isOffAtMax]). */
enum class ParameterUnit(val stepsPerUnit: Float) {
    Hz(1f),
    Ms(1f),
    Seconds(TENTH_STEPS_PER_UNIT),
    Percent(1f),
    Db(TENTH_STEPS_PER_UNIT),
    Choice(1f),
}

enum class ParameterCurve { Linear, Exponential }

/** Master: one output for the whole sound. Pads: one output per pad from the one base value (modulation is per pad). */
enum class ParameterScope { Master, Pads }

/** An [Effect], or [NoEffect] where a row or a card may have none. */
sealed interface EffectOrNone

data object NoEffect : EffectOrNone

/** The effect card a row belongs to. Output and Input have no rows with an off value, so they are never "on" and show no switch. */
enum class Effect : EffectOrNone {
    Delay, Reverb, Shimmer, Filter, Distortion, Resonator, Chorus, LoFi, InputEq, OutputEq, Output, Compressor, Input,
}

/** Where a row's value is saved, and what loading a Sound does to it. */
enum class RowSaved {
    /** In each Sound, which sets it on load. */
    Sound,

    /** With the phone's settings; loading a Sound leaves it. */
    Phone,

    /** Nowhere: back to its default on every Sound load (Reverb Freeze). */
    Never,
}

/** What the row does to its effect's on/off. */
sealed interface RowSwitch {
    /** The row never switches its effect. */
    data object None : RowSwitch

    /** At [neutral] the row leaves its effect off; a switch-on with nothing remembered gives it [firstOn] (default: it stays). */
    data class OffAt(val neutral: Float, val firstOn: Float = neutral) : RowSwitch
}

/** One sound parameter; data only (labels and hints come from string resources by [key]). */
data class ParameterRow(
    /** Persisted name (presets, wave 6): never renamed. */
    val key: String,
    val default: Float,
    val min: Float,
    val max: Float,
    val unit: ParameterUnit,
    val curve: ParameterCurve,
    val scope: ParameterScope,
    val effect: Effect,
    /** The card's main row: its value shows in the collapsed card's header. */
    val main: Boolean,
    val saved: RowSaved,
    /** Takes modulation (gestures, milestone 7). */
    val modulatable: Boolean,
    val switch: RowSwitch = RowSwitch.None,
    /** Options of a [ParameterUnit.Choice] row: its enum's entries, one per index from 0; empty for other units. */
    val choices: List<WireKeyed> = emptyList(),
    /** At its off value the effect is off whatever its other rows; an effect switch-off never parks it (Distortion Mix). */
    val gate: Boolean = false,
    /** The top end means Off (Input Damping, Choke); not an off value, so the row never switches its effect. */
    val offAtMax: Boolean = false,
    /** The macro that moves the row; only a [modulatable] row has one. */
    val macro: RowMacro = RowMacro.None,
    /** At its off value the row gives its first-on value while this other effect is pushed (Reverb Mix for Shimmer). */
    val openedBy: EffectOrNone = NoEffect,
    /** Drives an engine parameter (EngineTable.targets); false for a row only the app reads (Input Volume: the note path's hit gain). */
    val drivesEngine: Boolean = true,
)

/** The store's one clamp: into min..max; a Choice row to the nearest index, halves up. The caller rejects NaN and infinities first. */
fun ParameterRow.clamp(value: Float): Float {
    val clamped = if (value < min) min else if (value > max) max else value
    return if (unit == ParameterUnit.Choice) floor(clamped + CHOICE_ROUND_HALF) else clamped
}

/** In range and, for a Choice row, a whole index: what [clamp] gives back unchanged. NaN is no value of any row. */
fun ParameterRow.isValue(value: Float): Boolean = clamp(value) == value

/** Slider position 0..1 of [value]; an exponential row needs min > 0 (catalogue test). */
fun ParameterRow.toNormalised(value: Float): Float {
    if (max <= min) return 0f
    val n = if (curve == ParameterCurve.Exponential) ln(value / min) / ln(max / min) else (value - min) / (max - min)
    return if (n < 0f) 0f else if (n > 1f) 1f else n
}

/** Value at slider [position] 0..1 (clamped). */
fun ParameterRow.fromNormalised(position: Float): Float {
    val n = if (position < 0f) 0f else if (position > 1f) 1f else position
    return if (curve == ParameterCurve.Exponential) min * (max / min).pow(n) else min + n * (max - min)
}

/** An [ParameterRow.offAtMax] row whose value shows as its top step: Off. */
fun ParameterRow.isOffAtMax(value: Float): Boolean = offAtMax && round(value * unit.stepsPerUnit) >= round(max * unit.stepsPerUnit)

/** A card whose rows with an off state all end Off at the top (rows without one count for nothing): its header has no switch. */
fun isOffAtMaxCard(rows: List<ParameterRow>, effect: Effect): Boolean {
    var any = false
    for (index in 0 until rows.size) {
        val row = rows[index]
        if (row.effect != effect) continue
        if (row.switch is RowSwitch.OffAt) return false
        if (row.offAtMax) any = true
    }
    return any
}

/**
 * The signed modulation (slider travel) a macro at [level] 0..1 gives the row at [base] along [sweep], scaled by the effect's
 * [strength] 0..1: Raise adds strength × level of the row's travel to the base, held at the maximum; CutoffLower goes logarithmically
 * from min(base, [CUTOFF_SWEEP_TOP_HZ]) down by strength × level of that start (an exponential row). Exactly 0 at level or strength 0,
 * so the output is then the base itself.
 */
fun ParameterRow.macroPush(base: Float, level: Float, sweep: MacroSweep, strength: Float): Float {
    val push = strength * level
    if (push <= 0f) return 0f
    val from = toNormalised(base)
    val to =
        when (sweep) {
            MacroSweep.Raise -> if (from + push > 1f) 1f else from + push
            MacroSweep.CutoffLower -> toNormalised(if (base < CUTOFF_SWEEP_TOP_HZ) base else CUTOFF_SWEEP_TOP_HZ) * (1f - push)
        }
    return to - from
}

/** The effects whose rows [macro] moves, in catalogue order. */
fun macroEffects(rows: List<ParameterRow>, macro: Macro): List<Effect> {
    val effects = ArrayList<Effect>()
    for (index in 0 until rows.size) {
        val row = rows[index]
        val link = row.macro
        if (link is MacroLink && link.macro == macro && row.effect !in effects) effects.add(row.effect)
    }
    return effects
}
