package com.pdcraft.zenezing.domain.presets

import com.pdcraft.zenezing.domain.bank.BANK_DAN_TRANH
import com.pdcraft.zenezing.domain.bank.BANK_KIT_FUN
import com.pdcraft.zenezing.domain.bank.BANK_PIANO
import com.pdcraft.zenezing.domain.bank.FIRST_BANK
import com.pdcraft.zenezing.domain.catalogue.DampingCurve
import com.pdcraft.zenezing.domain.catalogue.DelayMode
import com.pdcraft.zenezing.domain.catalogue.FxCardId
import com.pdcraft.zenezing.domain.catalogue.ParameterRow
import com.pdcraft.zenezing.domain.gesture.GestureMath
import com.pdcraft.zenezing.domain.gesture.GestureSlot
import com.pdcraft.zenezing.domain.gesture.GestureSlots
import com.pdcraft.zenezing.domain.gesture.GestureTarget
import com.pdcraft.zenezing.domain.gesture.Macro
import com.pdcraft.zenezing.domain.json.Json
import com.pdcraft.zenezing.domain.json.JsonObjectReader
import com.pdcraft.zenezing.domain.json.JsonParse
import com.pdcraft.zenezing.domain.json.JsonProblem
import com.pdcraft.zenezing.domain.json.SavedValue
import com.pdcraft.zenezing.domain.json.parseJson
import com.pdcraft.zenezing.domain.pitch.PitchState

/** Bundled factory library: four pinned favourites, one bank each (owner's phone state, 2026-12-24). */
object FactoryPresets {
    const val ASSET_PATH = "presets/factory.v1.json"

    // Saved in state files, so an id stays when its Sound gets another instrument: the names are those of the first instruments.
    val ID_RECORDER = PresetId("factory-recorder")
    val ID_CELLO = PresetId("factory-cello")
    val ID_HAND_CHIMES = PresetId("factory-hand-chimes")
    val ID_TUBULAR_GLOCKENSPIEL_SHIMMER = PresetId("factory-tubular-glockenspiel-shimmer")

    /**
     * The library in the bundled asset [bytes] (the state file's `presets` object alone, values may be left out), or [defaultLibrary]
     * when they hold no Sound; empty when the asset cannot be read. What it finds wrong goes into [problems]; a shipped file has nothing
     * but left-out values.
     */
    fun parseOrDefault(bytes: ByteArray, catalogueRows: List<ParameterRow>, problems: MutableList<JsonProblem>): PresetLibrary {
        val root = (parseJson(bytes.decodeToString()) as? JsonParse.Parsed)?.value as? Json.Obj
        val bundled = root?.let { PresetCodec.decode(JsonObjectReader(it.fields, "", problems), catalogueRows) }
        val first = bundled?.presets?.firstOrNull()
        if (first == null) {
            problems.add(JsonProblem("", JsonProblem.Kind.Damage, "no factory Sound"))
            return defaultLibrary()
        }
        val active = bundled.presets.firstOrNull { SavedValue.Present(it.id) == bundled.activeId }
        if (active == null) problems.add(JsonProblem("activeId", JsonProblem.Kind.Difference, "unknown active Sound"))
        val presets = withinPinLimit(bundled.presets)
        if (presets != bundled.presets) problems.add(JsonProblem("presets", JsonProblem.Kind.Difference, "too many pinned Sounds"))
        return PresetLibrary((active ?: first).id, presets)
    }

    /** Pure fallback factory library matching `presets/factory.v1.json`. */
    @Suppress("LongMethod", "MagicNumber") // A data table: the asset's values, each beside its row key.
    fun defaultLibrary(): PresetLibrary =
        PresetLibrary(
            activeId = ID_RECORDER,
            presets =
                listOf(
                    PresetDocument(
                        id = ID_RECORDER,
                        name = PresetName.Factory,
                        pinned = true,
                        bank = FIRST_BANK,
                        rows =
                            mapOf(
                                "delay.time" to 614.533f,
                                "delay.feedback" to 55.63458f,
                                "delay.tone" to 32.01231f,
                                "delay.mode" to DelayMode.PingPong.ordinal.toFloat(),
                                "reverb.mix" to 30f,
                                "chorus.rate" to 0.6505155f,
                                "chorus.depth" to 96.726776f,
                                "compressor.release" to 179.39075f,
                                "input.volume_min" to -8f,
                                "master.volume" to -6.9977226f,
                            ),
                        visibleFxTabs = FxCardId.DEFAULT_VISIBLE,
                        pitch = PitchState(),
                        gestures =
                            GestureSlots.FACTORY.copy(
                                down = GestureSlot(GestureTarget.MacroTarget(Macro.Space)),
                                left = GestureSlot(GestureTarget.MacroTarget(Macro.Crunch), 33f),
                                right = GestureSlot(GestureTarget.MacroTarget(Macro.Magic)),
                            ),
                    ),
                    PresetDocument(
                        id = ID_CELLO,
                        name = PresetName.Factory,
                        pinned = true,
                        bank = BANK_PIANO,
                        rows =
                            mapOf(
                                "reverb.mix" to 30f,
                                "filter.resonance" to 16.864536f,
                                "input.volume_min" to -27f,
                                "input.damping_curve" to DampingCurve.HoldTwoThirds.ordinal.toFloat(),
                                "input.choke" to 1120.3636f,
                                "master.volume" to -2.5105438f,
                            ),
                        visibleFxTabs = FxCardId.DEFAULT_VISIBLE,
                        pitch = PitchState(),
                        gestures = GestureSlots.FACTORY,
                    ),
                    PresetDocument(
                        id = ID_HAND_CHIMES,
                        name = PresetName.Factory,
                        pinned = true,
                        bank = BANK_KIT_FUN,
                        rows =
                            mapOf(
                                "reverb.mix" to 30f,
                                "input.volume_min" to -10f,
                                "input.damping_curve" to DampingCurve.HoldTwoThirds.ordinal.toFloat(),
                                "input.choke" to 641.03564f,
                            ),
                        visibleFxTabs = FxCardId.DEFAULT_VISIBLE,
                        pitch = PitchState(),
                        gestures = GestureSlots.FACTORY,
                    ),
                    PresetDocument(
                        id = ID_TUBULAR_GLOCKENSPIEL_SHIMMER,
                        name = PresetName.Factory,
                        pinned = true,
                        bank = BANK_DAN_TRANH,
                        rows =
                            mapOf(
                                "delay.time" to 731.98804f,
                                "delay.feedback" to 31.228064f,
                                "reverb.size" to 85f,
                                "reverb.decay" to 5f,
                                "reverb.predelay" to 45f,
                                "filter.resonance" to 52.10954f,
                                "chorus.rate" to 0.91225624f,
                                "chorus.depth" to 51.296246f,
                                "eq.out.treble" to 0f,
                                "input.volume_min" to -26f,
                                "master.volume" to -0.596962f,
                            ),
                        visibleFxTabs = FxCardId.DEFAULT_VISIBLE,
                        pitch = PitchState(),
                        gestures =
                            GestureSlots.FACTORY.copy(
                                down = GestureSlot(GestureTarget.MacroTarget(Macro.Tone)),
                                left = GestureSlot(GestureTarget.PitchBend(reverse = true), GestureMath.PITCH_BEND_DEFAULT_SEMITONES),
                                right = GestureSlot(GestureTarget.PitchBend(reverse = false), GestureMath.PITCH_BEND_DEFAULT_SEMITONES),
                            ),
                    ),
                ),
        )
}
