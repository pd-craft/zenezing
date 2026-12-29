package com.pdcraft.zenezing.domain.catalogue

import com.pdcraft.zenezing.domain.catalogue.Effect.Chorus
import com.pdcraft.zenezing.domain.catalogue.Effect.Compressor
import com.pdcraft.zenezing.domain.catalogue.Effect.Delay
import com.pdcraft.zenezing.domain.catalogue.Effect.Distortion
import com.pdcraft.zenezing.domain.catalogue.Effect.Filter
import com.pdcraft.zenezing.domain.catalogue.Effect.Input
import com.pdcraft.zenezing.domain.catalogue.Effect.InputEq
import com.pdcraft.zenezing.domain.catalogue.Effect.LoFi
import com.pdcraft.zenezing.domain.catalogue.Effect.Output
import com.pdcraft.zenezing.domain.catalogue.Effect.OutputEq
import com.pdcraft.zenezing.domain.catalogue.Effect.Resonator
import com.pdcraft.zenezing.domain.catalogue.Effect.Reverb
import com.pdcraft.zenezing.domain.catalogue.Effect.Shimmer
import com.pdcraft.zenezing.domain.catalogue.ParameterCurve.Exponential
import com.pdcraft.zenezing.domain.catalogue.ParameterCurve.Linear
import com.pdcraft.zenezing.domain.catalogue.ParameterScope.Master
import com.pdcraft.zenezing.domain.catalogue.ParameterScope.Pads
import com.pdcraft.zenezing.domain.catalogue.ParameterUnit.Choice
import com.pdcraft.zenezing.domain.catalogue.ParameterUnit.Db
import com.pdcraft.zenezing.domain.catalogue.ParameterUnit.Hz
import com.pdcraft.zenezing.domain.catalogue.ParameterUnit.Ms
import com.pdcraft.zenezing.domain.catalogue.ParameterUnit.Percent
import com.pdcraft.zenezing.domain.catalogue.ParameterUnit.Seconds
import com.pdcraft.zenezing.domain.catalogue.RowSwitch.OffAt
import com.pdcraft.zenezing.domain.gesture.Macro
import com.pdcraft.zenezing.domain.gesture.MacroLink
import com.pdcraft.zenezing.domain.gesture.MacroSweep.CutoffLower
import com.pdcraft.zenezing.domain.gesture.MacroSweep.Raise
import com.pdcraft.zenezing.domain.touch.HitStrength

/** The production sound parameters; a row's index is its [ParameterId]. A new parameter is a new row; keys are never renamed. */
// Defaults are the start state: every effect off except the Output EQ's treble lift, Low Cut off, Limiter −6 dB, Damping and Choke Off.
object ParameterCatalogue {
    /** Filter Cutoff's open end, which is also its off value: the pads are not low-passed at rest. */
    const val FILTER_CUTOFF_OPEN_HZ = 22000f

    val rows: List<ParameterRow> = listOf(
        // Delay: only Mix switches the effect.
        ParameterRow(
            key = "delay.time", default = 500f, min = 10f, max = 2000f, unit = Ms, curve = Exponential, scope = Master, effect = Delay,
            main = false, saved = RowSaved.Sound, modulatable = false,
        ),
        // Feedback: the max is the engine's loop-gain limit (engine/dsp/echo.h kEchoMaxFeedback).
        ParameterRow(
            key = "delay.feedback", default = 50f, min = 0f, max = 95f, unit = Percent, curve = Linear, scope = Master, effect = Delay,
            main = false, saved = RowSaved.Sound, modulatable = false,
        ),
        ParameterRow(
            key = "delay.mix", default = 0f, min = 0f, max = 100f, unit = Percent, curve = Linear, scope = Master, effect = Delay,
            main = true, saved = RowSaved.Sound, modulatable = true, switch = OffAt(0f, firstOn = 30f),
            macro = MacroLink(Macro.Space, Raise),
        ),
        ParameterRow(
            key = "delay.tone", default = 100f, min = 0f, max = 100f, unit = Percent, curve = Linear, scope = Master, effect = Delay,
            main = false, saved = RowSaved.Sound, modulatable = false,
        ),
        ParameterRow(
            key = "delay.mode", default = 0f, min = 0f, max = 1f, unit = Choice, curve = Linear, scope = Master, effect = Delay,
            main = false, saved = RowSaved.Sound, modulatable = false, choices = DelayMode.entries,
        ),
        // Reverb: only Mix switches the effect; Freeze is never saved.
        ParameterRow(
            key = "reverb.size", default = 50f, min = 0f, max = 100f, unit = Percent, curve = Linear, scope = Master, effect = Reverb,
            main = false, saved = RowSaved.Sound, modulatable = false,
        ),
        ParameterRow(
            key = "reverb.decay", default = 2f, min = 0.2f, max = 30f, unit = Seconds, curve = Exponential, scope = Master, effect = Reverb,
            main = false, saved = RowSaved.Sound, modulatable = false,
        ),
        // Pre-delay: the max is the longest the engine's pre-delay ring is sized for (engine/dsp/reverb.h kReverbPreDelayMaxMs).
        ParameterRow(
            key = "reverb.predelay", default = 20f, min = 0f, max = 300f, unit = Ms, curve = Linear, scope = Master, effect = Reverb,
            main = false, saved = RowSaved.Sound, modulatable = false,
        ),
        ParameterRow(
            key = "reverb.tone", default = 100f, min = 0f, max = 100f, unit = Percent, curve = Linear, scope = Master, effect = Reverb,
            main = false, saved = RowSaved.Sound, modulatable = false,
        ),
        ParameterRow(
            key = "reverb.mix", default = 0f, min = 0f, max = 100f, unit = Percent, curve = Linear, scope = Master, effect = Reverb,
            main = true, saved = RowSaved.Sound, modulatable = true, switch = OffAt(0f, firstOn = 30f),
            macro = MacroLink(Macro.Space, Raise),
            openedBy = Shimmer,
        ),
        ParameterRow(
            key = "reverb.freeze", default = 0f, min = 0f, max = 1f, unit = Choice, curve = Linear, scope = Master, effect = Reverb,
            main = false, saved = RowSaved.Never, modulatable = false, choices = OffOn.entries,
        ),
        // Shimmer: heard only through the Reverb.
        ParameterRow(
            key = "shimmer.amount", default = 0f, min = 0f, max = 100f, unit = Percent, curve = Linear, scope = Master, effect = Shimmer,
            main = true, saved = RowSaved.Sound, modulatable = true, switch = OffAt(0f, firstOn = 30f),
            macro = MacroLink(Macro.Magic, Raise),
        ),
        // Filter: per-pad low-pass; Cutoff (open = off) or Mode Swell switches it on.
        ParameterRow(
            key = "filter.cutoff", default = FILTER_CUTOFF_OPEN_HZ, min = 400f, max = FILTER_CUTOFF_OPEN_HZ, unit = Hz,
            curve = Exponential, scope = Pads, effect = Filter, main = true, saved = RowSaved.Sound, modulatable = true,
            switch = OffAt(FILTER_CUTOFF_OPEN_HZ, firstOn = 2000f), macro = MacroLink(Macro.Tone, CutoffLower),
        ),
        ParameterRow(
            key = "filter.resonance", default = 0f, min = 0f, max = 100f, unit = Percent, curve = Linear, scope = Pads, effect = Filter,
            main = false, saved = RowSaved.Sound, modulatable = false,
        ),
        ParameterRow(
            key = "filter.mode", default = 0f, min = 0f, max = 1f, unit = Choice, curve = Linear, scope = Master, effect = Filter,
            main = false, saved = RowSaved.Sound, modulatable = false, switch = OffAt(0f), choices = FilterMode.entries,
        ),
        // Distortion: Drive switches it; Mix 0 is a gate (off whatever Drive).
        ParameterRow(
            key = "distortion.drive", default = 0f, min = 0f, max = 100f, unit = Percent, curve = Linear, scope = Pads, effect = Distortion,
            main = true, saved = RowSaved.Sound, modulatable = true, switch = OffAt(0f, firstOn = 30f),
            macro = MacroLink(Macro.Crunch, Raise),
        ),
        ParameterRow(
            key = "distortion.tone", default = 100f, min = 0f, max = 100f, unit = Percent, curve = Linear, scope = Master,
            effect = Distortion, main = false, saved = RowSaved.Sound, modulatable = false,
        ),
        ParameterRow(
            key = "distortion.mix", default = 100f, min = 0f, max = 100f, unit = Percent, curve = Linear, scope = Master,
            effect = Distortion, main = false, saved = RowSaved.Sound, modulatable = false, switch = OffAt(0f, firstOn = 100f), gate = true,
        ),
        // Output Volume: saved in presets, no off value, so the Output card has no switch.
        ParameterRow(
            key = "master.volume", default = 2f, min = -70f, max = 10f, unit = Db, curve = Linear, scope = Master, effect = Output,
            main = true, saved = RowSaved.Sound, modulatable = true,
        ),
        // Resonator: only Amount switches it. Out of the MVP (inaudible on real samples): no card, and never
        // saved (back to its default Off on every preset load).
        ParameterRow(
            key = "resonator.amount", default = 0f, min = 0f, max = 100f, unit = Percent, curve = Linear, scope = Master,
            effect = Resonator, main = true, saved = RowSaved.Never, modulatable = true, switch = OffAt(0f, firstOn = 30f),
        ),
        ParameterRow(
            key = "resonator.decay", default = 4f, min = 0.5f, max = 15f, unit = Seconds, curve = Exponential, scope = Master,
            effect = Resonator, main = false, saved = RowSaved.Never, modulatable = false,
        ),
        // Chorus: only Mix switches it.
        ParameterRow(
            key = "chorus.rate", default = 0.8f, min = 0.1f, max = 5f, unit = Hz, curve = Exponential, scope = Master, effect = Chorus,
            main = false, saved = RowSaved.Sound, modulatable = false,
        ),
        ParameterRow(
            key = "chorus.depth", default = 50f, min = 0f, max = 100f, unit = Percent, curve = Linear, scope = Master, effect = Chorus,
            main = false, saved = RowSaved.Sound, modulatable = true, macro = MacroLink(Macro.Magic, Raise),
        ),
        ParameterRow(
            key = "chorus.mix", default = 0f, min = 0f, max = 100f, unit = Percent, curve = Linear, scope = Master, effect = Chorus,
            main = true, saved = RowSaved.Sound, modulatable = true, switch = OffAt(0f, firstOn = 50f),
            macro = MacroLink(Macro.Magic, Raise),
        ),
        // Lo-Fi: each row switches it (Tone off = 100 %, no band limit).
        ParameterRow(
            key = "lofi.wobble", default = 0f, min = 0f, max = 100f, unit = Percent, curve = Linear, scope = Master, effect = LoFi,
            main = true, saved = RowSaved.Sound, modulatable = true, switch = OffAt(0f, firstOn = 30f),
            macro = MacroLink(Macro.Crunch, Raise),
        ),
        ParameterRow(
            key = "lofi.noise", default = 0f, min = 0f, max = 100f, unit = Percent, curve = Linear, scope = Master, effect = LoFi,
            main = false, saved = RowSaved.Sound, modulatable = false, switch = OffAt(0f, firstOn = 20f),
        ),
        ParameterRow(
            key = "lofi.tone", default = 100f, min = 0f, max = 100f, unit = Percent, curve = Linear, scope = Master, effect = LoFi,
            main = false, saved = RowSaved.Sound, modulatable = false, switch = OffAt(100f, firstOn = 60f),
        ),
        // EQ: Input at chain start, Output at chain end; separate switches. Output Treble +6 dB at start, so the EQ starts on;
        // a switch-on from flat brings only that lift back.
        ParameterRow(
            key = "eq.in.bass", default = 0f, min = -12f, max = 12f, unit = Db, curve = Linear, scope = Master, effect = InputEq,
            main = false, saved = RowSaved.Sound, modulatable = false, switch = OffAt(0f),
        ),
        ParameterRow(
            key = "eq.in.mid", default = 0f, min = -12f, max = 12f, unit = Db, curve = Linear, scope = Master, effect = InputEq,
            main = false, saved = RowSaved.Sound, modulatable = false, switch = OffAt(0f),
        ),
        ParameterRow(
            key = "eq.in.treble", default = 0f, min = -12f, max = 12f, unit = Db, curve = Linear, scope = Master, effect = InputEq,
            main = false, saved = RowSaved.Sound, modulatable = false, switch = OffAt(0f),
        ),
        ParameterRow(
            key = "eq.out.bass", default = 0f, min = -12f, max = 12f, unit = Db, curve = Linear, scope = Master, effect = OutputEq,
            main = false, saved = RowSaved.Sound, modulatable = false, switch = OffAt(0f),
        ),
        ParameterRow(
            key = "eq.out.mid", default = 0f, min = -12f, max = 12f, unit = Db, curve = Linear, scope = Master, effect = OutputEq,
            main = false, saved = RowSaved.Sound, modulatable = false, switch = OffAt(0f),
        ),
        ParameterRow(
            key = KEY_EQ_OUT_TREBLE, default = 6f, min = -12f, max = 12f, unit = Db, curve = Linear, scope = Master, effect = OutputEq,
            main = false, saved = RowSaved.Sound, modulatable = false, switch = OffAt(0f, firstOn = 6f),
        ),
        // Compressor: Amount 0 = off; it drives threshold, ratio and make-up along one curve in the engine mapping.
        ParameterRow(
            key = "compressor.amount", default = 0f, min = 0f, max = 100f, unit = Percent, curve = Linear, scope = Master,
            effect = Compressor, main = true, saved = RowSaved.Sound, modulatable = false, switch = OffAt(0f, firstOn = 50f),
        ),
        ParameterRow(
            key = "compressor.attack", default = 10f, min = 1f, max = 100f, unit = Ms, curve = Exponential, scope = Master,
            effect = Compressor, main = false, saved = RowSaved.Sound, modulatable = false,
        ),
        ParameterRow(
            key = "compressor.release", default = 150f, min = 20f, max = 1000f, unit = Ms, curve = Exponential, scope = Master,
            effect = Compressor, main = false, saved = RowSaved.Sound, modulatable = false,
        ),
        // Output Low Cut and Limiter: the phone's own settings, never in a preset.
        ParameterRow(
            key = "output.lowcut", default = 0f, min = 0f, max = 1f, unit = Choice, curve = Linear, scope = Master, effect = Output,
            main = false, saved = RowSaved.Phone, modulatable = false, choices = OffOn.entries,
        ),
        ParameterRow(
            key = "output.limiter", default = 3f, min = 0f, max = 3f, unit = Choice, curve = Linear, scope = Master, effect = Output,
            main = false, saved = RowSaved.Phone, modulatable = false, choices = LimiterCeiling.entries,
        ),
        // Input Volume: the hit gain in dB at the softest and at the hardest hit, the squared curve between them (HitStrength.gain);
        // only the note path reads them, no engine parameter. The max's max is the engine's hit-gain clamp (engine/core/engine.cpp
        // kMaxHitGain).
        ParameterRow(
            key = KEY_INPUT_VOLUME_MIN, default = -32f, min = -48f, max = 3f, unit = Db, curve = Linear, scope = Master, effect = Input,
            main = false, saved = RowSaved.Sound, modulatable = false, drivesEngine = false,
        ),
        ParameterRow(
            key = KEY_INPUT_VOLUME_MAX, default = 3f, min = -48f, max = 3f, unit = Db, curve = Linear, scope = Master, effect = Input,
            main = false, saved = RowSaved.Sound, modulatable = false, drivesEngine = false,
        ),
        // Input: the top end of each row is Off and its default, so notes ring naturally at start; no switch.
        ParameterRow(
            key = "input.damping", default = 8f, min = 0.3f, max = 8f, unit = Seconds, curve = Exponential, scope = Master, effect = Input,
            main = true, saved = RowSaved.Sound, modulatable = false, offAtMax = true,
        ),
        // Damping curve: the share of the Damping time a note holds before its fade; default hold a third.
        ParameterRow(
            key = "input.damping_curve", default = 1f, min = 0f, max = 2f, unit = Choice, curve = Linear, scope = Master, effect = Input,
            main = false, saved = RowSaved.Sound, modulatable = false, choices = DampingCurve.entries,
        ),
        ParameterRow(
            key = "input.choke", default = 1200f, min = 20f, max = 1200f, unit = Ms, curve = Exponential, scope = Master, effect = Input,
            main = false, saved = RowSaved.Sound, modulatable = false, offAtMax = true,
        ),
        // Pad Buses: how many pad buses (each its own Filter and Distortion) the pads share; a preset's sound choice. Default one bus:
        // the least audio thread time.
        ParameterRow(
            key = "input.pad_buses", default = 0f, min = 0f, max = 2f, unit = Choice, curve = Linear, scope = Master, effect = Input,
            main = false, saved = RowSaved.Sound, modulatable = false, choices = PadBuses.entries,
        ),
    )

    /** Input Volume row keys: the hit gain's dB at the softest and at the hardest hit. */
    const val KEY_INPUT_VOLUME_MIN = "input.volume_min"
    const val KEY_INPUT_VOLUME_MAX = "input.volume_max"

    /** Output EQ treble row key: a bank pick moves it (`reduceSelectBank`, `Reduce.kt`), so the reducer finds the row by it. */
    const val KEY_EQ_OUT_TREBLE = "eq.out.treble"

    /** The Input Volume rows' defaults packed for [HitStrength.gain]: the hit gain where no store value reaches (previews, tests). */
    val defaultHitVolumeDb: Int = HitStrength.packDbRange(defaultOf(KEY_INPUT_VOLUME_MIN), defaultOf(KEY_INPUT_VOLUME_MAX))

    private const val REVERB_ROOM_SIZE = 20f
    private const val REVERB_ROOM_DECAY = 0.7f
    private const val REVERB_ROOM_PREDELAY = 5f
    private const val REVERB_HALL_SIZE = 50f
    private const val REVERB_HALL_DECAY = 2f
    private const val REVERB_HALL_PREDELAY = 20f
    private const val REVERB_CAVE_SIZE = 85f
    private const val REVERB_CAVE_DECAY = 5f
    private const val REVERB_CAVE_PREDELAY = 45f
    private const val REVERB_INFINITE_SIZE = 100f
    private const val REVERB_INFINITE_DECAY = 30f
    private const val REVERB_INFINITE_PREDELAY = 30f

    /** One-tap Reverb character chips; keys map to string resources in `composeApp`. */
    val chips: List<EffectChip> = listOf(
        EffectChip(
            effect = Reverb,
            key = "room",
            values = listOf(
                "reverb.size" to REVERB_ROOM_SIZE,
                "reverb.decay" to REVERB_ROOM_DECAY,
                "reverb.predelay" to REVERB_ROOM_PREDELAY,
            ),
        ),
        EffectChip(
            effect = Reverb,
            key = "hall",
            values = listOf(
                "reverb.size" to REVERB_HALL_SIZE,
                "reverb.decay" to REVERB_HALL_DECAY,
                "reverb.predelay" to REVERB_HALL_PREDELAY,
            ),
        ),
        EffectChip(
            effect = Reverb,
            key = "cave",
            values = listOf(
                "reverb.size" to REVERB_CAVE_SIZE,
                "reverb.decay" to REVERB_CAVE_DECAY,
                "reverb.predelay" to REVERB_CAVE_PREDELAY,
            ),
        ),
        EffectChip(
            effect = Reverb,
            key = "infinite",
            values = listOf(
                "reverb.size" to REVERB_INFINITE_SIZE,
                "reverb.decay" to REVERB_INFINITE_DECAY,
                "reverb.predelay" to REVERB_INFINITE_PREDELAY,
            ),
        ),
    )

    /** The row with this key in [rows], which may have none. Cold paths only; hot paths keep the id. */
    fun find(rows: List<ParameterRow>, key: String): FoundRow {
        for (i in rows.indices) if (rows[i].key == key) return FoundRow.At(ParameterId(i))
        return FoundRow.None
    }

    /** Id of the row with this key; [rows] without it is a programmer error. Cold paths only, as [find]. */
    fun idOf(rows: List<ParameterRow>, key: String): ParameterId =
        when (val found = find(rows, key)) {
            is FoundRow.At -> found.id
            FoundRow.None -> error("ZENEZING catalogue: no row $key")
        }

    private fun defaultOf(key: String): Float = rows[idOf(rows, key).index].default
}

/** What [ParameterCatalogue.find] gives for a key. */
sealed interface FoundRow {
    data object None : FoundRow

    data class At(val id: ParameterId) : FoundRow
}
