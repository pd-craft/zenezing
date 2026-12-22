package com.pdcraft.zenezing.domain.presets

import com.pdcraft.zenezing.domain.bank.BANK_CELLO
import com.pdcraft.zenezing.domain.bank.BANK_HAND_CHIMES
import com.pdcraft.zenezing.domain.bank.BANK_TUBULAR_GLOCKENSPIEL
import com.pdcraft.zenezing.domain.bank.FIRST_BANK
import com.pdcraft.zenezing.domain.catalogue.FxCardId
import com.pdcraft.zenezing.domain.catalogue.ParameterRow
import com.pdcraft.zenezing.domain.gesture.GestureSlots
import com.pdcraft.zenezing.domain.json.Json
import com.pdcraft.zenezing.domain.json.JsonObjectReader
import com.pdcraft.zenezing.domain.json.JsonParse
import com.pdcraft.zenezing.domain.json.JsonProblem
import com.pdcraft.zenezing.domain.json.parseJson
import com.pdcraft.zenezing.domain.pitch.PitchState

/** Bundled factory library: four pinned favourites, one bank each, the fourth with Shimmer and Reverb. */
object FactoryPresets {
    const val ASSET_PATH = "presets/factory.v1.json"

    val ID_RECORDER = PresetId("factory-recorder")
    val ID_CELLO = PresetId("factory-cello")
    val ID_HAND_CHIMES = PresetId("factory-hand-chimes")
    val ID_TUBULAR_GLOCKENSPIEL_SHIMMER = PresetId("factory-tubular-glockenspiel-shimmer")

    private const val FAVOURITE_SHIMMER_AMOUNT = 70f
    private const val FAVOURITE_REVERB_MIX = 60f

    /**
     * The library in the bundled asset [bytes] (the state file's `presets` object alone, values may be left out), or [defaultLibrary]
     * when it is missing or holds no Sound. What it finds wrong goes into [problems]; a shipped file has nothing but left-out values.
     */
    fun parseOrDefault(bytes: ByteArray?, catalogueRows: List<ParameterRow>, problems: MutableList<JsonProblem>): PresetLibrary {
        val root = bytes?.let { parseJson(it.decodeToString()) as? JsonParse.Parsed }?.value as? Json.Obj
        val bundled = root?.let { PresetCodec.decode(JsonObjectReader(it.fields, "", problems), catalogueRows) }
        val first = bundled?.presets?.firstOrNull()
        if (first == null) {
            problems.add(JsonProblem("", JsonProblem.Kind.Damage, "no factory Sound"))
            return defaultLibrary()
        }
        val active = bundled.presets.firstOrNull { it.id == bundled.activeId }
        if (active == null) problems.add(JsonProblem("activeId", JsonProblem.Kind.Difference, "unknown active Sound"))
        val presets = withinPinLimit(bundled.presets)
        if (presets != bundled.presets) problems.add(JsonProblem("presets", JsonProblem.Kind.Difference, "too many pinned Sounds"))
        return PresetLibrary((active ?: first).id, presets)
    }

    /** Pure fallback factory library matching `presets/factory.v1.json`. */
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
                        rows = emptyMap(),
                        visibleFxTabs = FxCardId.DEFAULT_VISIBLE,
                        pitch = PitchState(),
                        gestures = GestureSlots.FACTORY,
                    ),
                    PresetDocument(
                        id = ID_CELLO,
                        name = PresetName.Factory,
                        pinned = true,
                        bank = BANK_CELLO,
                        rows = emptyMap(),
                        visibleFxTabs = FxCardId.DEFAULT_VISIBLE,
                        pitch = PitchState(),
                        gestures = GestureSlots.FACTORY,
                    ),
                    PresetDocument(
                        id = ID_HAND_CHIMES,
                        name = PresetName.Factory,
                        pinned = true,
                        bank = BANK_HAND_CHIMES,
                        rows = emptyMap(),
                        visibleFxTabs = FxCardId.DEFAULT_VISIBLE,
                        pitch = PitchState(),
                        gestures = GestureSlots.FACTORY,
                    ),
                    PresetDocument(
                        id = ID_TUBULAR_GLOCKENSPIEL_SHIMMER,
                        name = PresetName.Factory,
                        pinned = true,
                        bank = BANK_TUBULAR_GLOCKENSPIEL,
                        rows = mapOf("shimmer.amount" to FAVOURITE_SHIMMER_AMOUNT, "reverb.mix" to FAVOURITE_REVERB_MIX),
                        visibleFxTabs = setOf(FxCardId.Input, FxCardId.Shimmer, FxCardId.Reverb, FxCardId.Output),
                        pitch = PitchState(),
                        gestures = GestureSlots.FACTORY,
                    ),
                ),
        )
}
