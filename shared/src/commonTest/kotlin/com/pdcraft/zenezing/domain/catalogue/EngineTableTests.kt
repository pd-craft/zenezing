package com.pdcraft.zenezing.domain.catalogue

import com.pdcraft.zenezing.domain.touch.PadConfig
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

@Suppress("FunctionName")
class EngineTableTests {
    private val rows = ParameterCatalogue.rows

    private fun row(key: String): ParameterRow = rows[ParameterCatalogue.find(rows, key)!!.index]

    // Each row that drives the engine drives at least one existing engine parameter: a pad row one lane per pad, a master row
    // one lane; no key in the table is missing from the catalogue, and no engine parameter has two rows.
    @Test
    fun Catalogue_EveryRowMapsToAnEngineParameter() {
        assertEquals(rows.filter { it.drivesEngine }.map { it.key }.toSet(), EngineTable.targets.keys)
        val driven = mutableListOf<Int>()
        for (row in rows.filter { it.drivesEngine }) {
            val targets = EngineTable.targets.getValue(row.key)
            assertTrue(targets.isNotEmpty(), row.key)
            for (target in targets) {
                assertTrue(target.parameter.value in 0 until EngineParameter.COUNT, row.key)
                val lanes = if (row.scope == ParameterScope.Pads) PadConfig.PAD_BUS_COUNT else 1
                assertEquals(lanes, EngineTable.lanes[target.parameter.value], row.key)
                driven += target.parameter.value
            }
        }
        assertEquals(driven.size, driven.toSet().size, "an engine parameter driven by two rows")
        assertEquals(EngineParameter.COUNT, EngineTable.lanes.size)
        assertEquals(EngineParameter.COUNT, EngineTable.startValues.size)
    }

    // Only the Input Volume rows drive no engine parameter (the note path reads them), so the table has no entry for them.
    @Test
    fun Catalogue_OnlyTheVolumeRowsDriveNoEngineParameter() {
        assertEquals(listOf("input.volume_min", "input.volume_max"), rows.filter { !it.drivesEngine }.map { it.key })
        for (row in rows.filter { !it.drivesEngine }) assertEquals(null, EngineTable.targets[row.key], row.key)
    }

    // The engine starts at the catalogue: each target's start value is its row default through the row's map.
    @Test
    fun StartValues_EqualMappedCatalogueDefaults() {
        for (row in rows.filter { it.drivesEngine }) {
            for (target in EngineTable.targets.getValue(row.key)) {
                val expected = engineValue(row, target.map, row.default)
                val start = EngineTable.startValues[target.parameter.value]
                assertTrue(expected == start, "${row.key} → ${target.parameter.value}: mapped default $expected, start value $start")
            }
        }
    }

    // The Compressor card's Amount is the master DuckVolume stage: threshold, ratio, make-up and sidechain along one curve.
    @Test
    fun CompressorAmount_DrivesTheMasterCompressorStage() {
        val amount = row("compressor.amount")
        val targets = EngineTable.targets.getValue("compressor.amount")
        assertEquals(
            listOf(
                EngineTarget(EngineParameter.COMPRESSOR_THRESHOLD, EngineValueMap.CompressorThreshold),
                EngineTarget(EngineParameter.COMPRESSOR_RATIO, EngineValueMap.CompressorRatio),
                EngineTarget(EngineParameter.COMPRESSOR_MAKEUP, EngineValueMap.CompressorMakeup),
                EngineTarget(EngineParameter.COMPRESSOR_SIDECHAIN, EngineValueMap.CompressorSidechain),
            ),
            targets,
        )
        val atHalf = targets.map { engineValue(amount, it.map, 50f) }
        assertEquals(-15f, atHalf[0])
        assertEquals(3.5f, atHalf[1])
        assertEquals(0.5f * 15f * (1f - 1f / 3.5f), atHalf[2], 1e-6f)
        assertEquals(0f, atHalf[3])
        // Off: no threshold (0 dB, or -0 dB, which the engine reads alike), ratio 1, no make-up.
        val atZero = targets.map { engineValue(amount, it.map, 0f) }
        for ((index, expected) in listOf(0f, 1f, 0f, 0f).withIndex()) {
            assertTrue(expected == atZero[index], "target $index: ${atZero[index]}")
        }
    }

    @Test
    fun EngineValue_MapsRowUnits() {
        assertEquals(0.3f, engineValue(row("delay.mix"), EngineValueMap.Fraction, 30f))
        assertEquals(1f, engineValue(row("filter.resonance"), EngineValueMap.ResonanceQ, 0f))
        assertEquals(5.5f, engineValue(row("filter.resonance"), EngineValueMap.ResonanceQ, 100f))
        assertEquals(0.15f, engineValue(row("compressor.release"), EngineValueMap.MsToSeconds, 150f))
        assertEquals(1234f, engineValue(row("filter.cutoff"), EngineValueMap.Identity, 1234f))
        // Damping and Choke: the top step is Off (engine 0); below it the time itself.
        assertEquals(0f, engineValue(row("input.damping"), EngineValueMap.Identity, 8f))
        assertEquals(0f, engineValue(row("input.damping"), EngineValueMap.Identity, 7.96f))
        assertEquals(7f, engineValue(row("input.damping"), EngineValueMap.Identity, 7f))
        assertEquals(0f, engineValue(row("input.choke"), EngineValueMap.Identity, 1200f))
        assertEquals(1000f, engineValue(row("input.choke"), EngineValueMap.Identity, 1000f))
        // An old preset's Off values (Damping 4 s, Choke 500 ms) load as real times, unconverted.
        assertEquals(4f, engineValue(row("input.damping"), EngineValueMap.Identity, 4f))
        assertEquals(500f, engineValue(row("input.choke"), EngineValueMap.Identity, 500f))
        // Damping curve: the choice index is the engine's DampingCurve value.
        val curveTargets = EngineTable.targets["input.damping_curve"]
        assertEquals(listOf(EngineTarget(EngineParameter.DAMPING_CURVE, EngineValueMap.Identity)), curveTargets)
        assertEquals(listOf(0f, 1f, 2f), (0..2).map { engineValue(row("input.damping_curve"), EngineValueMap.Identity, it.toFloat()) })
        // Pad Buses: option index → bus count.
        val padBuses = row("input.pad_buses")
        assertEquals(listOf(1f, 4f, 9f), (0..2).map { engineValue(padBuses, EngineValueMap.PadBusCount, it.toFloat()) })
    }

    // The fingerprint the engine's chain definition also holds, recomputed from this side's names, ids, lanes and start
    // values: a one-sided edit (a rename, renumber or id swap included) fails here or in the engine's twin test. The names
    // are this side's spelling; the engine's test lists the same names against its own ids.
    @Test
    fun Fingerprint_MatchesTheTable() {
        val names = arrayOfNulls<String>(EngineParameter.COUNT)
        for ((name, id) in NAMED) names[id.value] = name
        var hash = 0xcbf29ce484222325uL
        fun byte(value: Int) {
            hash = hash xor (value and 0xFF).toULong()
            hash *= 0x100000001b3uL
        }
        fun word(value: Int) {
            for (shift in 0 until 4) byte(value ushr (8 * shift))
        }
        word(EngineParameter.COUNT)
        for (p in 0 until EngineParameter.COUNT) {
            val name = assertNotNull(names[p], "no name for id $p")
            for (char in name) byte(char.code)
            byte(0)
            word(EngineTable.lanes[p])
            word(EngineTable.startValues[p].toRawBits())
        }
        assertEquals(EngineTable.FINGERPRINT, hash)
    }
}

// Every engine parameter's name against its id here, for the fingerprint.
private val NAMED =
    listOf(
        "DELAY_TIME" to EngineParameter.DELAY_TIME,
        "DELAY_FEEDBACK" to EngineParameter.DELAY_FEEDBACK,
        "DELAY_MIX" to EngineParameter.DELAY_MIX,
        "DELAY_TONE" to EngineParameter.DELAY_TONE,
        "DELAY_MODE" to EngineParameter.DELAY_MODE,
        "REVERB_SIZE" to EngineParameter.REVERB_SIZE,
        "REVERB_DECAY" to EngineParameter.REVERB_DECAY,
        "REVERB_PRE_DELAY" to EngineParameter.REVERB_PRE_DELAY,
        "REVERB_TONE" to EngineParameter.REVERB_TONE,
        "REVERB_MIX" to EngineParameter.REVERB_MIX,
        "REVERB_FREEZE" to EngineParameter.REVERB_FREEZE,
        "SHIMMER_AMOUNT" to EngineParameter.SHIMMER_AMOUNT,
        "FILTER_CUTOFF" to EngineParameter.FILTER_CUTOFF,
        "FILTER_RESONANCE" to EngineParameter.FILTER_RESONANCE,
        "FILTER_SWELL" to EngineParameter.FILTER_SWELL,
        "DISTORTION_DRIVE" to EngineParameter.DISTORTION_DRIVE,
        "DISTORTION_TONE" to EngineParameter.DISTORTION_TONE,
        "DISTORTION_MIX" to EngineParameter.DISTORTION_MIX,
        "MASTER_VOLUME" to EngineParameter.MASTER_VOLUME,
        "RESONATOR_AMOUNT" to EngineParameter.RESONATOR_AMOUNT,
        "RESONATOR_DECAY" to EngineParameter.RESONATOR_DECAY,
        "CHORUS_RATE" to EngineParameter.CHORUS_RATE,
        "CHORUS_DEPTH" to EngineParameter.CHORUS_DEPTH,
        "CHORUS_MIX" to EngineParameter.CHORUS_MIX,
        "LOFI_WOBBLE" to EngineParameter.LOFI_WOBBLE,
        "LOFI_NOISE" to EngineParameter.LOFI_NOISE,
        "LOFI_TONE" to EngineParameter.LOFI_TONE,
        "INPUT_EQ_BASS" to EngineParameter.INPUT_EQ_BASS,
        "INPUT_EQ_MID" to EngineParameter.INPUT_EQ_MID,
        "INPUT_EQ_TREBLE" to EngineParameter.INPUT_EQ_TREBLE,
        "OUTPUT_EQ_BASS" to EngineParameter.OUTPUT_EQ_BASS,
        "OUTPUT_EQ_MID" to EngineParameter.OUTPUT_EQ_MID,
        "OUTPUT_EQ_TREBLE" to EngineParameter.OUTPUT_EQ_TREBLE,
        "COMPRESSOR_THRESHOLD" to EngineParameter.COMPRESSOR_THRESHOLD,
        "COMPRESSOR_RATIO" to EngineParameter.COMPRESSOR_RATIO,
        "COMPRESSOR_MAKEUP" to EngineParameter.COMPRESSOR_MAKEUP,
        "COMPRESSOR_SIDECHAIN" to EngineParameter.COMPRESSOR_SIDECHAIN,
        "COMPRESSOR_ATTACK" to EngineParameter.COMPRESSOR_ATTACK,
        "COMPRESSOR_RELEASE" to EngineParameter.COMPRESSOR_RELEASE,
        "LOW_CUT" to EngineParameter.LOW_CUT,
        "LIMITER" to EngineParameter.LIMITER,
        "DAMPING" to EngineParameter.DAMPING,
        "CHOKE" to EngineParameter.CHOKE,
        "RESONATOR_TUNE" to EngineParameter.RESONATOR_TUNE,
        "MASTER_PITCH_SHIFT" to EngineParameter.MASTER_PITCH_SHIFT,
        "MASTER_FINE_TUNE" to EngineParameter.MASTER_FINE_TUNE,
        "PAD_BUSES" to EngineParameter.PAD_BUSES,
        "DAMPING_CURVE" to EngineParameter.DAMPING_CURVE,
    )
