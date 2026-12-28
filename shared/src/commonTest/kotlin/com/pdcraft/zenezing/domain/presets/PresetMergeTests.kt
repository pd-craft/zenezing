package com.pdcraft.zenezing.domain.presets

import com.pdcraft.zenezing.domain.bank.FIRST_BANK
import com.pdcraft.zenezing.domain.catalogue.Effect
import com.pdcraft.zenezing.domain.catalogue.MacroStrengths
import com.pdcraft.zenezing.domain.catalogue.ParameterCatalogue
import com.pdcraft.zenezing.domain.catalogue.RowSaved
import com.pdcraft.zenezing.domain.catalogue.clamp
import com.pdcraft.zenezing.domain.gesture.GestureSlot
import com.pdcraft.zenezing.domain.gesture.GestureSlots
import com.pdcraft.zenezing.domain.gesture.MacroPositions
import com.pdcraft.zenezing.domain.json.SavedValue
import kotlin.test.Test
import kotlin.test.assertEquals

@Suppress("FunctionName")
class PresetMergeTests {
    private val rows = ParameterCatalogue.rows
    private val factory = FactoryPresets.defaultLibrary()
    private val cello = factory.presets[1]
    private val own = PresetDocument(id = PresetId("own"), name = PresetName.Default(1), pinned = false, bank = FIRST_BANK)

    private fun PresetLibrary.with(sound: PresetDocument): PresetLibrary =
        copy(presets = presets.map { if (it.id == sound.id) sound else it })

    @Test
    fun Merge_FactoryOrder_SavedSoundInItsPlace_OthersAfter() {
        val edited = cello.copy(rows = mapOf("reverb.mix" to 40f))

        val merged = mergeSaved(SavedPresets(SavedValue.Present(own.id), listOf(own, edited)), factory)

        assertEquals(factory.presets.map { it.id } + own.id, merged.presets.map { it.id })
        assertEquals(edited, merged.presets[1])
        assertEquals(own.id, merged.activeId)
    }

    @Test
    fun Merge_NothingSavedOrUnknownActive_GivesTheFactory() {
        assertEquals(factory, mergeSaved(SavedPresets(SavedValue.Missing, emptyList()), factory))
        assertEquals(factory, mergeSaved(SavedPresets(SavedValue.Present(PresetId("gone")), emptyList()), factory))
    }

    @Test
    fun Merge_PinsBeyondTheLimit_Dropped() {
        val merged = mergeSaved(SavedPresets(SavedValue.Missing, listOf(own.copy(pinned = true))), factory)
        assertEquals(factory.presets.map { it.id }, merged.presets.filter { it.pinned }.map { it.id })
        // A factory Sound the file unpinned leaves its place to the own one.
        val swapped = mergeSaved(SavedPresets(SavedValue.Missing, listOf(own.copy(pinned = true), cello.copy(pinned = false))), factory)
        assertEquals(factory.presets.map { it.id } - cello.id + own.id, swapped.presets.filter { it.pinned }.map { it.id })
    }

    // A captured Sound has every row, the factory file only some: equal once both are filled with the defaults.
    @Test
    fun Saved_UntouchedFactorySound_IsLeftOut_FilledOrNot() {
        val everyRow = rows.filter { it.saved == RowSaved.Sound }.associate { it.key to it.clamp(cello.rows[it.key] ?: it.default) }
        for (sound in listOf(cello, cello.copy(rows = everyRow))) {
            assertEquals(emptyList(), savedPresets(factory.with(sound), factory, rows).presets)
        }
    }

    // A control set back to 0 from below gives -0: the same sound, which no file tells apart.
    @Test
    fun Saved_NegativeZero_IsNoDifference() {
        fun silent(zero: Float) =
            cello.copy(
                rows = mapOf("delay.mix" to zero),
                gestures = GestureSlots(up = GestureSlot(amount = zero)),
                macros = MacroPositions(space = zero),
                macroStrengths = MacroStrengths.FULL.with(Effect.Delay, zero),
            )
        assertEquals(emptyList(), savedPresets(factory.with(silent(-0f)), factory.with(silent(0f)), rows).presets)
    }

    // Saving a loaded file again must give the same text, so own Sounds go where a load puts them.
    @Test
    fun Saved_OwnSoundsAfterTheFactoryOnes() {
        val library = factory.with(cello.copy(pinned = false)).let { it.copy(presets = listOf(own) + it.presets) }
        assertEquals(listOf(cello.id, own.id), savedPresets(library, factory, rows).presets.map { it.id })
    }

    @Test
    fun Saved_AnyDifferenceOrAnOwnSound_IsSavedWithEveryRow() {
        val changed =
            listOf(
                cello.copy(rows = mapOf("reverb.mix" to 40f)),
                cello.copy(pinned = false),
                cello.copy(bank = FIRST_BANK),
                cello.copy(name = PresetName.Typed("Mine")),
            )
        for (sound in changed) {
            val saved = savedPresets(factory.with(sound), factory, rows).presets.single()
            assertEquals(cello.id, saved.id)
            assertEquals(rows.filter { it.saved == RowSaved.Sound }.map { it.key }.toSet(), saved.rows.keys)
        }
        assertEquals(listOf(own.id), savedPresets(factory.copy(presets = factory.presets + own), factory, rows).presets.map { it.id })
    }
}
