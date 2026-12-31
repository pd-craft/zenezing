package com.pdcraft.zenezing.domain.bank

import com.pdcraft.zenezing.domain.pitch.NO_MIDI
import com.pdcraft.zenezing.domain.touch.BANK_LAYOUT_SIZE
import com.pdcraft.zenezing.domain.touch.LAYERS_PER_PAD
import com.pdcraft.zenezing.domain.touch.PadConfig
import com.pdcraft.zenezing.domain.touch.PadLayoutMode
import kotlin.math.abs

/** [LayoutEntry.fileIndex] of a pad slot with nothing to play. */
const val NO_FILE = -1

private val SILENT_ENTRY = LayoutEntry(fileIndex = NO_FILE, gain = 0f, shiftSemitones = 0)

private const val SEMITONES_PER_OCTAVE = 12
private const val WHOLE_TONE = 2
private const val MAJOR_THIRD = 4
private const val FIFTH = 7

// C major: the semitones of each scale step above C; the melody layouts climb it from their lowest step, so that C4 starts the middle row.
private val C_MAJOR = intArrayOf(0, 2, 4, 5, 7, 9, 11)
private const val G3_STEP = 3 * 7 + 4 // octave 3 (MIDI 48 = C3) times seven steps, plus G's step
private const val E3_STEP = 3 * 7 + 2 // octave 3 times seven steps, plus E's step
private const val C_MIDI_OCTAVE_OFFSET = 1 // MIDI 12 × (octave + 1) is that octave's C

// The scales' notes from the bottom-left pad, row by row, in C.
private val PENTATONIC = intArrayOf(55, 57, 60, 62, 64, 67, 69, 72, 74) // G3 A3 C4, D4 E4 G4, A4 C5 D5
private val HIJAZ = intArrayOf(48, 55, 58, 60, 61, 64, 65, 67, 70) // C3 G3 A#3, C4 C#4 E4, F4 G4 A#4
private val ONOLEO = intArrayOf(48, 55, 56, 60, 64, 65, 67, 68, 72) // C3 G3 G#3, C4 E4 F4, G4 G#4 C5
private val AEGEAN = intArrayOf(48, 52, 55, 59, 60, 64, 66, 67, 71) // C3 E3 G3, B3 C4 E4, F#4 G4 B4

// Lowest note (the bottom-left pad) of each hexagonal layout.
private const val WICKI_COMPACT_LOWEST = 53 // F3
private const val WICKI_FULL_LOWEST = 49 // C#3
private const val HARMONIC_COMPACT_LOWEST = 53 // F3
private const val HARMONIC_FULL_LOWEST = 52 // E3

private const val PIANO_LOWEST = 48 // C3

// The Resonator's strings on a layout in C: the C major triad over three octaves (C3 to G5).
private val C_TRIAD_STRINGS = listOf(48, 52, 55, 60, 64, 67, 72, 76, 79)

/**
 * The note each pad of [layout] plays before pitch, in its pad order: Grid3x3 climbs C major from G3 and Major15 from E3, row by row
 * from the bottom-left, so C4 is the first pad of the middle row on both; a scale climbs its own notes the same way; Wicki-Hayden
 * rows step a whole tone right, a fifth up-right and a fourth up-left; Harmonic Table columns step a fifth up, a major third up-right
 * and a minor third down-right; the piano steps a semitone from C3.
 */
fun layoutNotes(layout: PadLayoutMode): List<Int> =
    List(layout.padCount) { pad ->
        val line = layout.lineOf(pad)
        val slot = layout.slotOf(pad)
        val rowFromBottom = layout.lines.size - 1 - line
        val climb = rowFromBottom * layout.lines[line] + slot // the rectangular layouts' place from the bottom-left pad
        when (layout) {
            PadLayoutMode.Grid3x3 -> cMajor(G3_STEP, climb)
            PadLayoutMode.Major15 -> cMajor(E3_STEP, climb)
            PadLayoutMode.Pentatonic -> PENTATONIC[climb]
            PadLayoutMode.Hijaz -> HIJAZ[climb]
            PadLayoutMode.Onoleo -> ONOLEO[climb]
            PadLayoutMode.Aegean -> AEGEAN[climb]
            PadLayoutMode.WickiCompact -> wicki(WICKI_COMPACT_LOWEST, rowFromBottom, slot)
            PadLayoutMode.WickiFull -> wicki(WICKI_FULL_LOWEST, rowFromBottom, slot)
            PadLayoutMode.HarmonicCompact -> harmonic(HARMONIC_COMPACT_LOWEST, column = line, fromBottom = layout.lines[line] - 1 - slot)
            PadLayoutMode.HarmonicFull -> harmonic(HARMONIC_FULL_LOWEST, column = line, fromBottom = layout.lines[line] - 1 - slot)
            PadLayoutMode.Piano -> PIANO_LOWEST + pad
        }
    }

private fun cMajor(lowestStep: Int, step: Int): Int {
    val absolute = lowestStep + step
    return SEMITONES_PER_OCTAVE * (absolute / C_MAJOR.size + C_MIDI_OCTAVE_OFFSET) + C_MAJOR[absolute % C_MAJOR.size]
}

// A long row (even from the bottom) starts at the octave, the short row between sits a fifth up-right of the row below.
private fun wicki(lowest: Int, rowFromBottom: Int, slot: Int): Int =
    lowest + SEMITONES_PER_OCTAVE * (rowFromBottom / 2) + FIFTH * (rowFromBottom % 2) + WHOLE_TONE * slot

// Two columns to the right is a semitone up (a major third up-right, then a minor third down-right).
private fun harmonic(lowest: Int, column: Int, fromBottom: Int): Int = lowest + FIFTH * fromBottom + column / 2 + MAJOR_THIRD * (column % 2)

/**
 * Each pad's note on [layout] for [bank] before pitch: [NO_MIDI] for an unpitched bank, else the layout's notes, a 9-pad bank on the
 * 3 × 3 grid included (the grid is melodic, C4 the first pad of the middle row).
 */
fun padNotes(bank: BankDefinition, layout: PadLayoutMode): List<Int> =
    if (bank.pitched) layoutNotes(layout) else List(layout.padCount) { NO_MIDI }

/**
 * The engine's bank layout ([BANK_LAYOUT_SIZE] entries, index pad × [LAYERS_PER_PAD] + layer) of [bank] on [layout] over [files] =
 * [bankFiles] of [bank]: an unpitched kit's pad plays its own sample in its own slot; a pitched bank's pad plays, per layer, the bank's
 * recording nearest its note, shifted to it. The slots after the layout's pads (or the kit's) are silent.
 */
fun bankLayout(bank: BankDefinition, files: List<SampleClip>, layout: PadLayoutMode): List<LayoutEntry> {
    val through = !bank.pitched
    val notes = if (through) emptyList() else layoutNotes(layout)
    return List(BANK_LAYOUT_SIZE) { index ->
        val pad = index / LAYERS_PER_PAD
        val layer = index % LAYERS_PER_PAD
        val own = if (through) bank.pads.getOrNull(pad) else null
        when {
            pad >= layout.padCount -> SILENT_ENTRY
            through -> own?.let { layoutEntry(files, it.sampleFor(layer), it.midi) } ?: SILENT_ENTRY
            else -> layoutEntry(files, nearestSample(bank, layer, notes[pad]), notes[pad])
        }
    }
}

private fun layoutEntry(files: List<SampleClip>, sample: SampleClip, soundingMidi: Int): LayoutEntry =
    LayoutEntry(
        fileIndex = files.indexOfFirst { it.file == sample.file },
        gain = layerGain(sample),
        shiftSemitones = shiftSemitones(soundingMidi = soundingMidi, recordedMidi = sample.recordedMidi),
    )

// Of the bank's samples for [layer], the one recorded nearest [midi]; a tie goes to the lower recording (shifted up), then to the first
// pad in manifest order.
private fun nearestSample(bank: BankDefinition, layer: Int, midi: Int): SampleClip {
    var best = bank.pads.first().sampleFor(layer)
    for (pad in bank.pads) {
        val sample = pad.sampleFor(layer)
        val distance = abs(midi - sample.recordedMidi)
        val bestDistance = abs(midi - best.recordedMidi)
        if (distance < bestDistance || (distance == bestDistance && sample.recordedMidi < best.recordedMidi)) best = sample
    }
    return best
}

/**
 * The notes of the Resonator's [PadConfig.PAD_BUS_COUNT] strings for [bank] before pitch: a pitched bank rings at the C major triad
 * (every layout is in C), an unpitched one not at all ([NO_MIDI]).
 */
fun resonatorStrings(bank: BankDefinition): List<Int> = if (bank.pitched) C_TRIAD_STRINGS else List(PadConfig.PAD_BUS_COUNT) { NO_MIDI }
