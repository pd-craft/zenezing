package com.pdcraft.zenezing.domain.presets

import com.pdcraft.zenezing.domain.bank.BANK_CELLO
import com.pdcraft.zenezing.domain.bank.BANK_HAND_CHIMES
import com.pdcraft.zenezing.domain.bank.BANK_TUBULAR_GLOCKENSPIEL
import com.pdcraft.zenezing.domain.bank.FIRST_BANK
import com.pdcraft.zenezing.domain.catalogue.FxCardId
import com.pdcraft.zenezing.domain.catalogue.ParameterRow
import com.pdcraft.zenezing.domain.gesture.GestureSlots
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
     * Fills the pinned favourites up to [PresetLibrary.MAX_PINNED_PRESETS] from [factory] by id: an unpinned copy is pinned in
     * place, a missing one is appended. A read-only newer library and a full pin row come back as the same instance.
     */
    fun fillUpFavourites(library: PresetLibrary, factory: PresetLibrary): PresetLibrary {
        if (library.readOnlyNewerSchema) return library
        var presets = library.presets
        var pinned = presets.count { it.pinned }
        for (favourite in factory.presets.filter { it.pinned }) {
            if (pinned >= PresetLibrary.MAX_PINNED_PRESETS) break
            val index = presets.indexOfFirst { it.id == favourite.id }
            if (index < 0) {
                presets = presets + favourite
                pinned++
            } else if (!presets[index].pinned) {
                presets = presets.mapIndexed { i, doc -> if (i == index) doc.copy(pinned = true) else doc }
                pinned++
            }
        }
        return if (presets === library.presets) library else library.copy(presets = presets)
    }

    /** Parses the bundled JSON asset [bytes] when present and valid, falling back to [defaultLibrary]. */
    fun parseOrDefault(bytes: ByteArray?, catalogueRows: List<ParameterRow>): PresetLibrary {
        if (bytes != null) {
            val decoded = PresetCodec.decodeLibrary(bytes.decodeToString(), catalogueRows)
            if (decoded is PresetDecodeResult.Valid) return decoded.library
        }
        return defaultLibrary()
    }

    /** Pure fallback factory library matching `presets/factory.v1.json`. */
    fun defaultLibrary(): PresetLibrary =
        PresetLibrary(
            schemaVersion = PresetLibrary.CURRENT_SCHEMA_VERSION,
            activeId = ID_RECORDER,
            presets =
                listOf(
                    PresetDocument(
                        id = ID_RECORDER,
                        name = PresetName.Factory(FIRST_BANK),
                        pinned = true,
                        bank = FIRST_BANK,
                        rows = emptyMap(),
                        visibleFxTabs = FxCardId.DEFAULT_VISIBLE,
                        pitch = PitchState(),
                        gestures = GestureSlots.FACTORY,
                    ),
                    PresetDocument(
                        id = ID_CELLO,
                        name = PresetName.Factory(BANK_CELLO),
                        pinned = true,
                        bank = BANK_CELLO,
                        rows = emptyMap(),
                        visibleFxTabs = FxCardId.DEFAULT_VISIBLE,
                        pitch = PitchState(),
                        gestures = GestureSlots.FACTORY,
                    ),
                    PresetDocument(
                        id = ID_HAND_CHIMES,
                        name = PresetName.Factory(BANK_HAND_CHIMES),
                        pinned = true,
                        bank = BANK_HAND_CHIMES,
                        rows = emptyMap(),
                        visibleFxTabs = FxCardId.DEFAULT_VISIBLE,
                        pitch = PitchState(),
                        gestures = GestureSlots.FACTORY,
                    ),
                    PresetDocument(
                        id = ID_TUBULAR_GLOCKENSPIEL_SHIMMER,
                        name = PresetName.Factory(BANK_TUBULAR_GLOCKENSPIEL),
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
