package com.pdcraft.zenezing.domain.presets

import com.pdcraft.zenezing.domain.catalogue.ParameterCatalogue
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

/** Reads the bundled asset from the `shared` module's working directory (Gradle host tests run there). */
@Suppress("FunctionName")
class FactoryPresetsParityTests {
    private fun decodeBundled(): PresetLibrary {
        val bundled = File("../androidApp/src/main/assets/${FactoryPresets.ASSET_PATH}")
        assertTrue(bundled.isFile, "bundled factory file not found: ${bundled.absolutePath}")
        val result = PresetCodec.decodeLibrary(bundled.readText(), ParameterCatalogue.rows)
        return assertIs<PresetDecodeResult.Valid>(result).library
    }

    @Test
    fun BundledFile_DecodesToDefaultLibrary() {
        assertEquals(FactoryPresets.defaultLibrary(), decodeBundled())
    }

    @Test
    fun BundledFile_PinsMaxPinnedPresets() {
        assertEquals(PresetLibrary.MAX_PINNED_PRESETS, decodeBundled().pinnedPresets().size)
    }
}
