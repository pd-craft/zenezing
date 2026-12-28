package com.pdcraft.zenezing.domain.bank

import com.pdcraft.zenezing.domain.touch.BANK_LAYOUT_SIZE
import com.pdcraft.zenezing.domain.touch.HitStrength
import com.pdcraft.zenezing.domain.touch.LAYERS_PER_PAD
import com.pdcraft.zenezing.domain.touch.PadLayoutMode
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertSame
import kotlin.test.assertTrue

@Suppress("FunctionName")
class BankDefinitionTests {
    private fun bank(test: TestBank): BankDefinition = (parseManifest(manifestJson(test)) as ManifestParse.Parsed).banks[0]

    private fun sample(frames: Int = 1000, startTrimMs: Double = 0.0, endTrimMs: Double = 0.0, gain: Float = 1f, gainDb: Float = 0f) =
        SampleClip(
            "a.wav",
            60,
            gain,
            sampleRate = 44100,
            bits = 16,
            channels = 2,
            frames = frames,
            startTrimMs = startTrimMs,
            endTrimMs = endTrimMs,
            gainDb = gainDb,
        )

    @Test
    fun MsToFrames_RoundsToTheNearestFrameAtTheFilesRate() {
        // 44.1 kHz: 0.9 ms = 39.69 frames (floor would give 39), 0.5 ms = 22.05 (ceiling would give 23).
        assertEquals(40L, msToFrames(0.9, 44100))
        assertEquals(22L, msToFrames(0.5, 44100))
        // 48 kHz: 6.67 ms = 320.16 frames, 0.01 ms = 0.48.
        assertEquals(320L, msToFrames(6.67, 48000))
        assertEquals(0L, msToFrames(0.01, 48000))
        assertEquals(48000L, msToFrames(1000.0, 48000))
        // A half rounds up: 0.25 ms at 2 kHz = 0.5 frames.
        assertEquals(1L, msToFrames(0.25, 2000))
        assertEquals(0L, msToFrames(0.0, 44100))
    }

    @Test
    fun TrimFrames_InTheFilesRate_LeavingAtLeastOneFrame() {
        // 44.1 kHz, 1000 frames: 10 ms = 441 frames, 12.65 ms = 557.87 → 558.
        assertEquals(
            TrimFrames.Trimmed(startTrimFrames = 441, endTrimFrames = 558),
            trimFrames(sample(startTrimMs = 10.0, endTrimMs = 12.65)),
        )
        assertEquals(TrimFrames.Trimmed(startTrimFrames = 0, endTrimFrames = 0), trimFrames(sample()))
        // 441 + 559 = 1000: no frame left.
        assertEquals(TrimFrames.OutOfRange, trimFrames(sample(startTrimMs = 10.0, endTrimMs = 12.67)))
        assertEquals(TrimFrames.OutOfRange, trimFrames(sample(startTrimMs = 22.7)))
        assertEquals(TrimFrames.OutOfRange, trimFrames(sample(endTrimMs = 22.7)))
        assertEquals(TrimFrames.OutOfRange, trimFrames(sample(startTrimMs = 1e12, endTrimMs = 1e12)))
    }

    @Test
    fun TrimFrames_RefusesNegativeOrNotFiniteTrims() {
        assertEquals(TrimFrames.OutOfRange, trimFrames(sample(startTrimMs = -0.01)))
        assertEquals(TrimFrames.OutOfRange, trimFrames(sample(endTrimMs = -1.0)))
        assertEquals(TrimFrames.OutOfRange, trimFrames(sample(startTrimMs = Double.NaN)))
        assertEquals(TrimFrames.OutOfRange, trimFrames(sample(endTrimMs = Double.POSITIVE_INFINITY)))
    }

    @Test
    fun DbToLinear_AmplitudeDecibels() {
        assertEquals(1f, dbToLinear(0f))
        assertEquals(0.5f, dbToLinear(-6.0206f), 1e-5f)
        assertEquals(10f, dbToLinear(20f), 1e-4f)
    }

    @Test
    fun LayerGain_IsCalibratedGainTimesTheGainDb() {
        assertEquals(1.5f, layerGain(sample(gain = 1.5f)))
        assertEquals(3f, layerGain(sample(gain = 1.5f, gainDb = 6.0206f)), 1e-4f)
    }

    @Test
    fun Layout_PlaysTheLayerGainWithItsGainDb() {
        // The grid's C4 (pad 3) loud plays the n60 loud recording (file index 0, calibrated gain 1), at +6.0206 dB at 2.
        val text = manifestJson(TestBank("two", twoLayers = true)).replaceFirst("\"gainDb\":0.0", "\"gainDb\":6.0206")
        val definition = (parseManifest(text) as ManifestParse.Parsed).banks[0]
        val layout = bankLayout(definition, bankFiles(definition), PadLayoutMode.Grid3x3)
        assertEquals(2f, layout[3 * LAYERS_PER_PAD + HitStrength.LOUD].gain, 1e-4f)
    }

    @Test
    fun Shift_IsSoundingMinusRecordedNote() {
        // The test bank's C4 pad plays its A3 recording, A4 its G4 recording (bank export).
        assertEquals(3, shiftSemitones(soundingMidi = 60, recordedMidi = 57))
        assertEquals(2, shiftSemitones(soundingMidi = 69, recordedMidi = 67))
        assertEquals(0, shiftSemitones(soundingMidi = 50, recordedMidi = 50))
        assertEquals(-5, shiftSemitones(soundingMidi = 55, recordedMidi = 60))
    }

    @Test
    fun TwoLayers_MediumPlaysSoft() {
        val pad = bank(TestBank("two", twoLayers = true)).pads[4]
        assertSame(pad.loud, pad.sampleFor(HitStrength.LOUD))
        assertSame(pad.soft, pad.sampleFor(HitStrength.MEDIUM))
        assertSame(pad.soft, pad.sampleFor(HitStrength.SOFT))
    }

    @Test
    fun ThreeLayers_EachLayerPlaysItsOwn() {
        val pad = bank(TestBank("three")).pads[4]
        assertEquals("three/n64-loud.wav", pad.sampleFor(HitStrength.LOUD).file)
        assertEquals("three/n64-medium.wav", pad.sampleFor(HitStrength.MEDIUM).file)
        assertEquals("three/n64-soft.wav", pad.sampleFor(HitStrength.SOFT).file)
    }

    @Test
    fun Files_EachSharedFileOnceInFirstUseOrder() {
        val files = bankFiles(bank(TestBank("two", twoLayers = true)))
        // Five recordings (pads 0, 2, 4, 6, 8; odd pads share them) × two layers.
        assertEquals(10, files.size)
        assertEquals(listOf("two/n60-loud.wav", "two/n60-soft.wav", "two/n62-loud.wav"), files.take(3).map { it.file })
    }

    @Test
    fun Layout_PadTimesLayersWithFileGainAndShift() {
        val definition = bank(TestBank("two", twoLayers = true))
        val files = bankFiles(definition)
        val layout = bankLayout(definition, files, PadLayoutMode.Grid3x3)
        assertEquals(BANK_LAYOUT_SIZE, layout.size)
        // Pad 0 (F4), medium: the soft clip of the E4 recording (F4 lies between E4 and F#4, the lower wins), one semitone up, at the
        // soft layer's gain.
        val entry = layout[0 * LAYERS_PER_PAD + HitStrength.MEDIUM]
        assertEquals("two/n64-soft.wav", files[entry.fileIndex].file)
        assertEquals(LayoutEntry(entry.fileIndex, gain = 1.5f, shiftSemitones = 1), entry)
        // Pad 6 (G3), loud: the lowest recording (C4, file index 0) five semitones down.
        assertEquals(LayoutEntry(0, gain = 1f, shiftSemitones = -5), layout[6 * LAYERS_PER_PAD + HitStrength.LOUD])
        // The pad slots after the bank's nine are silent.
        assertEquals(LayoutEntry(NO_FILE, gain = 0f, shiftSemitones = 0), layout[TestBank.PAD_COUNT * LAYERS_PER_PAD])
        assertEquals(LayoutEntry(NO_FILE, gain = 0f, shiftSemitones = 0), layout.last())
    }

    @Test
    fun Header_MatchesOnlyTheManifestFacts() {
        val sample = sample(frames = 1000)
        assertTrue(headerMatches(sample, sampleRate = 44100, bits = 16, channels = 2, frames = 1000))
        assertFalse(headerMatches(sample, sampleRate = 44100, bits = 16, channels = 2, frames = 999))
        assertFalse(headerMatches(sample, sampleRate = 44100, bits = 16, channels = 1, frames = 1000))
        assertFalse(headerMatches(sample, sampleRate = 48000, bits = 16, channels = 2, frames = 1000))
        assertFalse(headerMatches(sample, sampleRate = 44100, bits = 24, channels = 2, frames = 1000))
    }
}
