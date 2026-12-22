package com.pdcraft.zenezing.domain.presets

import com.pdcraft.zenezing.domain.catalogue.ParameterCatalogue
import com.pdcraft.zenezing.domain.json.JsonProblem
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Reads the bundled asset (bundledFactoryFile). */
@Suppress("FunctionName")
class FactoryPresetsParityTests {
    private fun decodeBundled(): PresetLibrary {
        val bundled = bundledFactoryFile()
        assertTrue(bundled.isFile, "bundled factory file not found: ${bundled.absolutePath}")
        val problems = ArrayList<JsonProblem>()
        val library = FactoryPresets.parseOrDefault(bundled.readBytes(), ParameterCatalogue.rows, problems)
        // Shipped data leaves values out, nothing else.
        assertEquals(emptyList(), problems.filter { it.kind != JsonProblem.Kind.LeftOut })
        return library
    }

    @Test
    fun BundledFile_DecodesToDefaultLibrary() {
        assertEquals(FactoryPresets.defaultLibrary(), decodeBundled())
    }

    @Test
    fun FactoryFile_WithOnePinTooMany_KeepsTheFirstOnes_AndSaysSo() {
        val sounds = (0..PresetLibrary.MAX_PINNED_PRESETS).joinToString(",") { """{"id":"s$it","bank":"b","pinned":true}""" }
        val file = """{"activeId":"s0","presets":[$sounds]}""".encodeToByteArray()
        val problems = ArrayList<JsonProblem>()
        val library = FactoryPresets.parseOrDefault(file, ParameterCatalogue.rows, problems)
        assertEquals(listOf(true, true, true, true, false), library.presets.map { it.pinned })
        assertEquals(listOf("presets"), problems.filter { it.kind != JsonProblem.Kind.LeftOut }.map { it.path })
    }

    @Test
    fun BundledFile_PinsMaxPinnedPresets() {
        assertEquals(PresetLibrary.MAX_PINNED_PRESETS, decodeBundled().pinnedPresets().size)
    }
}
