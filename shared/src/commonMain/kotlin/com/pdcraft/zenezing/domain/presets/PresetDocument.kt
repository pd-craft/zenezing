package com.pdcraft.zenezing.domain.presets

import com.pdcraft.zenezing.domain.bank.BankId
import com.pdcraft.zenezing.domain.catalogue.FxCardId
import com.pdcraft.zenezing.domain.catalogue.MacroStrengths
import com.pdcraft.zenezing.domain.gesture.GestureSlots
import com.pdcraft.zenezing.domain.gesture.MacroPositions
import com.pdcraft.zenezing.domain.json.Json
import com.pdcraft.zenezing.domain.pitch.PitchState

/** Stable unique identifier for a preset document. */
@JvmInline
value class PresetId(val value: String) {
    init {
        require(value.isNotBlank()) { "PresetId must not be blank" }
    }
}

/**
 * A preset's name: data carries keys, never display text.
 * [Typed] holds a user-entered name (shown as typed); [Default] and [Factory] map to string resources in the UI.
 */
sealed interface PresetName {
    data class Typed(val text: String) : PresetName

    data class Default(val number: Int) : PresetName {
        init {
            require(number >= 1) { "Default preset number must be >= 1: $number" }
        }
    }

    data class Factory(val bank: BankId) : PresetName
}

/**
 * One persisted sound preset: base values of Persist rows, bank, visible FX tabs, pitch, slide directions, macro positions and
 * strengths, and preserved unknown keys for downgrade safety. Never stores phone settings, latches, LastOn, or a live gesture value.
 */
data class PresetDocument(
    val id: PresetId,
    val name: PresetName,
    val pinned: Boolean,
    val bank: BankId,
    val rows: Map<String, Float> = emptyMap(),
    val visibleFxTabs: Set<FxCardId> = FxCardId.DEFAULT_VISIBLE,
    val unknownVisibleFxTabs: List<String> = emptyList(),
    val pitch: PitchState = PitchState(),
    val gestures: GestureSlots = GestureSlots.OFF,
    val macros: MacroPositions = MacroPositions(),
    val macroStrengths: MacroStrengths = MacroStrengths.FULL,
    val unknownFields: Map<String, Json> = emptyMap(),
)

/**
 * Ordered collection of presets with one active preset and a schema version.
 * When [readOnlyNewerSchema] is true, the app preserves the on-disk file and never overwrites it.
 */
data class PresetLibrary(
    val schemaVersion: Int = CURRENT_SCHEMA_VERSION,
    val activeId: PresetId,
    val presets: List<PresetDocument>,
    val readOnlyNewerSchema: Boolean = false,
    val unknownFields: Map<String, Json> = emptyMap(),
) {
    init {
        require(schemaVersion > 0) { "schemaVersion must be > 0: $schemaVersion" }
        require(presets.isNotEmpty()) { "PresetLibrary must contain at least one preset" }
        require(presets.any { it.id == activeId }) { "activeId ${activeId.value} not in presets" }
    }

    /** The currently active preset document. */
    fun activePreset(): PresetDocument = presets.first { it.id == activeId }

    /** Pinned presets in list order, capped at [MAX_PINNED_PRESETS]. */
    fun pinnedPresets(): List<PresetDocument> = presets.filter { it.pinned }.take(MAX_PINNED_PRESETS)

    companion object {
        const val CURRENT_SCHEMA_VERSION = 1
        const val MAX_PINNED_PRESETS = 4
        const val MAX_TYPED_NAME_LENGTH = 12
        const val MAX_FILE_BYTES = 512 * 1024
        const val FILE_NAME = "presets.v1.json"
    }
}

/** Trims [raw] and clamps to at most [maxCodePoints] Unicode code points without splitting a UTF-16 surrogate pair. */
fun clampPresetName(raw: String, maxCodePoints: Int = PresetLibrary.MAX_TYPED_NAME_LENGTH): String {
    val trimmed = raw.trim()
    if (trimmed.isEmpty() || maxCodePoints <= 0) return ""
    var codePoints = 0
    var index = 0
    while (index < trimmed.length && codePoints < maxCodePoints) {
        val c = trimmed[index]
        index += if (c.isHighSurrogate() && index + 1 < trimmed.length && trimmed[index + 1].isLowSurrogate()) 2 else 1
        codePoints++
    }
    return trimmed.substring(0, index)
}
