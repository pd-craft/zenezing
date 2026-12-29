package com.pdcraft.zenezing.domain.presets

import com.pdcraft.zenezing.domain.bank.BankId
import com.pdcraft.zenezing.domain.catalogue.FxCardId
import com.pdcraft.zenezing.domain.catalogue.MacroStrengths
import com.pdcraft.zenezing.domain.gesture.GestureSlots
import com.pdcraft.zenezing.domain.gesture.MacroPositions
import com.pdcraft.zenezing.domain.json.SavedValue
import com.pdcraft.zenezing.domain.pitch.PitchState
import kotlin.jvm.JvmInline

/** Stable unique identifier for a preset document. */
@JvmInline
value class PresetId(val value: String) {
    init {
        require(value.isNotBlank()) { "PresetId must not be blank" }
    }
}

/**
 * A preset's name: data carries keys, never display text.
 * [Typed] holds a user-entered name (shown as typed); [Default] and [Factory] map to string resources in the UI, [Factory] by the
 * Sound's own bank.
 */
sealed interface PresetName {
    data class Typed(val text: String) : PresetName {
        init {
            require(text.isNotEmpty() && text == clampPresetName(text)) { "typed name empty or not clamped (${text.length} chars)" }
        }
    }

    data class Default(val number: Int) : PresetName {
        init {
            require(number >= 1) { "Default preset number must be >= 1: $number" }
        }
    }

    data object Factory : PresetName
}

/**
 * One persisted sound preset: base values of RowSaved.Sound rows (a missing one is at its default), bank, visible FX tabs, pitch, slide
 * directions, macro positions and strengths. Never stores Phone or Never rows, LastOn, or a live gesture value.
 */
data class PresetDocument(
    val id: PresetId,
    val name: PresetName,
    val pinned: Boolean,
    val bank: BankId,
    val rows: Map<String, Float> = emptyMap(),
    val visibleFxTabs: Set<FxCardId> = FxCardId.DEFAULT_VISIBLE,
    val pitch: PitchState = PitchState(),
    val gestures: GestureSlots = GestureSlots.OFF,
    val macros: MacroPositions = MacroPositions(),
    val macroStrengths: MacroStrengths = MacroStrengths.FULL,
) {
    init {
        for ((key, value) in rows) require(value.isFinite()) { "row $key is not finite: $value" }
    }
}

/** Ordered collection of presets with one active preset; [withinPinLimit] makes a list fit. */
data class PresetLibrary(
    val activeId: PresetId,
    val presets: List<PresetDocument>,
) {
    init {
        require(presets.isNotEmpty()) { "PresetLibrary must contain at least one preset" }
        require(presets.any { it.id == activeId }) { "activeId ${activeId.value} not in presets" }
        require(presets.distinctBy { it.id }.size == presets.size) { "repeated preset id in ${presets.map { it.id.value }}" }
        require(presets.count { it.pinned } <= MAX_PINNED_PRESETS) { "more than $MAX_PINNED_PRESETS pinned presets" }
    }

    /** The currently active preset document. */
    fun activePreset(): PresetDocument = presets.first { it.id == activeId }

    /** Pinned presets in list order, at most [MAX_PINNED_PRESETS]. */
    fun pinnedPresets(): List<PresetDocument> = presets.filter { it.pinned }

    companion object {
        const val MAX_PINNED_PRESETS = 4
        const val MAX_TYPED_NAME_LENGTH = 12
    }
}

/** The `presets` object of a state file: the Sounds that no longer follow the factory file, and the playing one's id, if it has one. */
data class SavedPresets(val activeId: SavedValue<PresetId>, val presets: List<PresetDocument>)

/** Clamps [raw] to at most [maxCodePoints] Unicode code points without splitting a surrogate pair, and trims both ends. */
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
    return trimmed.substring(0, index).trimEnd()
}
