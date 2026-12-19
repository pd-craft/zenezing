package com.dpcraft.zenezing.domain.presets

import com.dpcraft.zenezing.domain.bank.BANK_ELECTRO_FLUTE
import com.dpcraft.zenezing.domain.bank.BANK_SAPE
import com.dpcraft.zenezing.domain.bank.FIRST_BANK
import com.dpcraft.zenezing.domain.catalogue.FxCardId
import com.dpcraft.zenezing.domain.catalogue.ParameterRow
import com.dpcraft.zenezing.domain.gesture.GestureSlots
import com.dpcraft.zenezing.domain.pitch.PitchState

/** Bundled factory library: four pinned favourites (one per POC bank, plus a Mid Handpan Sound with Shimmer and Reverb). */
object FactoryPresets {
    const val ASSET_PATH = "presets/factory.v1.json"

    val ID_MID_HANDPAN = PresetId("factory-mid-handpan")
    val ID_SAPE = PresetId("factory-sape")
    val ID_ELECTRO_FLUTE = PresetId("factory-electro-flute")
    val ID_MID_HANDPAN_SHIMMER = PresetId("factory-mid-handpan-shimmer")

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
            activeId = ID_MID_HANDPAN,
            presets =
                listOf(
                    PresetDocument(
                        id = ID_MID_HANDPAN,
                        name = PresetName.Factory(FIRST_BANK),
                        pinned = true,
                        bank = FIRST_BANK,
                        rows = emptyMap(),
                        visibleFxTabs = FxCardId.DEFAULT_VISIBLE,
                        pitch = PitchState(),
                        gestures = GestureSlots.FACTORY,
                    ),
                    PresetDocument(
                        id = ID_SAPE,
                        name = PresetName.Factory(BANK_SAPE),
                        pinned = true,
                        bank = BANK_SAPE,
                        rows = emptyMap(),
                        visibleFxTabs = FxCardId.DEFAULT_VISIBLE,
                        pitch = PitchState(),
                        gestures = GestureSlots.FACTORY,
                    ),
                    PresetDocument(
                        id = ID_ELECTRO_FLUTE,
                        name = PresetName.Factory(BANK_ELECTRO_FLUTE),
                        pinned = true,
                        bank = BANK_ELECTRO_FLUTE,
                        rows = emptyMap(),
                        visibleFxTabs = FxCardId.DEFAULT_VISIBLE,
                        pitch = PitchState(),
                        gestures = GestureSlots.FACTORY,
                    ),
                    PresetDocument(
                        id = ID_MID_HANDPAN_SHIMMER,
                        name = PresetName.Factory(FIRST_BANK),
                        pinned = true,
                        bank = FIRST_BANK,
                        rows = mapOf("shimmer.amount" to FAVOURITE_SHIMMER_AMOUNT, "reverb.mix" to FAVOURITE_REVERB_MIX),
                        visibleFxTabs = setOf(FxCardId.Input, FxCardId.Shimmer, FxCardId.Reverb, FxCardId.Output),
                        pitch = PitchState(),
                        gestures = GestureSlots.FACTORY,
                    ),
                ),
        )
}
