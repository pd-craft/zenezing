package com.pdcraft.zenezing.domain.presets

import com.pdcraft.zenezing.domain.catalogue.Effect
import com.pdcraft.zenezing.domain.catalogue.ParameterRow
import com.pdcraft.zenezing.domain.catalogue.RowSaved
import com.pdcraft.zenezing.domain.catalogue.clamp
import com.pdcraft.zenezing.domain.gesture.GestureDirection
import com.pdcraft.zenezing.domain.gesture.Macro
import com.pdcraft.zenezing.domain.json.SavedValue
import com.pdcraft.zenezing.domain.json.orDefault

/**
 * The library a start or an import gets: the [factory] Sounds in their order, each replaced by the saved one of the same id, then the
 * other [saved] Sounds. Pins beyond [PresetLibrary.MAX_PINNED_PRESETS] are dropped; an unknown active id reads as the factory's.
 */
fun mergeSaved(saved: SavedPresets, factory: PresetLibrary): PresetLibrary {
    val savedById = saved.presets.associateBy { it.id }
    val factoryIds = factory.presets.mapTo(HashSet()) { it.id }
    val presets = factory.presets.map { savedById[it.id] ?: it } + saved.presets.filter { it.id !in factoryIds }
    val activeId = saved.activeId.orDefault(factory.activeId)
    return PresetLibrary(
        activeId = if (presets.any { it.id == activeId }) activeId else factory.activeId,
        presets = withinPinLimit(presets),
    )
}

/** [presets] with only the first [PresetLibrary.MAX_PINNED_PRESETS] pins kept. */
fun withinPinLimit(presets: List<PresetDocument>): List<PresetDocument> {
    var pins = 0
    return presets.map { if (it.pinned && ++pins > PresetLibrary.MAX_PINNED_PRESETS) it.copy(pinned = false) else it }
}

/** [library] with only the RowSaved.Sound rows of [catalogueRows] in its Sounds, each clamped to its row. */
fun withinCatalogue(library: PresetLibrary, catalogueRows: List<ParameterRow>): PresetLibrary {
    val soundRows = catalogueRows.filter { it.saved == RowSaved.Sound }
    return library.copy(
        presets =
            library.presets.map { sound ->
                val values = LinkedHashMap<String, Float>()
                for (row in soundRows) sound.rows[row.key]?.let { values[row.key] = row.clamp(it) }
                sound.copy(rows = values)
            },
    )
}

/**
 * What [library] saves: every Sound that differs from its [factory] Sound, whole, so a later change of a default or of the factory file
 * never alters it. A Sound equal to its factory Sound is left out and follows the build's factory file.
 */
fun savedPresets(library: PresetLibrary, factory: PresetLibrary, catalogueRows: List<ParameterRow>): SavedPresets {
    val factoryById = factory.presets.associate { it.id to withEveryRow(it, catalogueRows) }
    val changed = library.presets.map { withEveryRow(it, catalogueRows) }.filter { it != factoryById[it.id] }
    // In the order mergeSaved gives back, so saving a loaded file again writes the same text.
    val (ofFactory, others) = changed.partition { it.id in factoryById }
    return SavedPresets(SavedValue.Present(library.activeId), ofFactory + others)
}

/** [doc] with every value written out; -0 becomes 0 throughout: the same sound, but boxed or in a data class the two are not equal. */
private fun withEveryRow(doc: PresetDocument, catalogueRows: List<ParameterRow>): PresetDocument =
    doc.copy(
        rows =
            catalogueRows.filter { it.saved == RowSaved.Sound }.associate { row ->
                row.key to row.clamp(doc.rows[row.key] ?: row.default) + 0f
            },
        gestures =
            GestureDirection.entries.fold(doc.gestures) { slots, direction ->
                val slot = slots.of(direction)
                slots.with(direction, slot.copy(amount = slot.amount + 0f))
            },
        macros = Macro.entries.fold(doc.macros) { positions, macro -> positions.with(macro, positions.of(macro) + 0f) },
        macroStrengths =
            Effect.entries.fold(doc.macroStrengths) { strengths, effect -> strengths.with(effect, strengths.percent(effect) + 0f) },
    )
