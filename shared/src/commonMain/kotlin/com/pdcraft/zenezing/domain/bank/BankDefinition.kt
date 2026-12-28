package com.pdcraft.zenezing.domain.bank

import com.pdcraft.zenezing.domain.touch.HitStrength
import com.pdcraft.zenezing.domain.touch.LAYERS_PER_PAD
import kotlin.math.pow
import kotlin.math.roundToLong

private const val MS_PER_SECOND = 1000.0

// Amplitude decibels: 20 dB per factor of ten.
private const val DB_PER_DECADE = 20f

/**
 * A sample bank as its manifest gives it: [pads] in slot order (on the 3 × 3 grid of a 9-pad bank, row-major from the top-left);
 * [pitched] false = a kit whose pads keep their own sounds and slots on every pad layout (bankLayout).
 */
data class BankDefinition(val id: BankId, val pads: List<PadDefinition>, val pitched: Boolean = true)

/** A pad: its sounding MIDI note and its sample per layer; [medium] is [soft] in a two-layer bank. */
data class PadDefinition(val midi: Int, val loud: SampleClip, val medium: SampleClip, val soft: SampleClip)

/**
 * One sample file of a pad layer: where it is, the note it was recorded at, its calibrated gain, the facts its WAV header must show
 * and the owner's settings (time cut from its start and end, decibels on top of the calibrated gain).
 */
data class SampleClip(
    val file: String,
    val recordedMidi: Int,
    val gain: Float,
    val sampleRate: Int,
    val bits: Int,
    val channels: Int,
    val frames: Int,
    val startTrimMs: Double,
    val endTrimMs: Double,
    val gainDb: Float,
)

/** Where one bank layout entry plays from: an index into [bankFiles], the layer's gain and its shift. */
data class LayoutEntry(val fileIndex: Int, val gain: Float, val shiftSemitones: Int)

/** Frames of [durationMs] at [sampleRate] Hz, rounded to the nearest frame (a half rounds up); [durationMs] finite. */
fun msToFrames(durationMs: Double, sampleRate: Int): Long = (durationMs * sampleRate / MS_PER_SECOND).roundToLong()

/** What [trimFrames] found. */
sealed interface TrimFrames {
    /** Frames cut from a file's start and end at load; the clip keeps [startTrimFrames, frames − endTrimFrames). */
    data class Trimmed(val startTrimFrames: Int, val endTrimFrames: Int) : TrimFrames

    /** A trim is negative or not finite, or the two leave no frame. */
    data object OutOfRange : TrimFrames
}

/** [sample]'s trims in frames at its file's own rate; [TrimFrames.OutOfRange] when they do not fit the clip. */
fun trimFrames(sample: SampleClip): TrimFrames {
    if (!isValidTrimMs(sample.startTrimMs) || !isValidTrimMs(sample.endTrimMs)) return TrimFrames.OutOfRange
    val start = msToFrames(sample.startTrimMs, sample.sampleRate)
    val end = msToFrames(sample.endTrimMs, sample.sampleRate)
    // Each below frames first, so the sum cannot overflow.
    return if (start < sample.frames && end < sample.frames && start + end < sample.frames) {
        TrimFrames.Trimmed(startTrimFrames = start.toInt(), endTrimFrames = end.toInt())
    } else {
        TrimFrames.OutOfRange
    }
}

private fun isValidTrimMs(ms: Double): Boolean = ms.isFinite() && ms >= 0.0

/** The linear amplitude factor of [gainDb] decibels. */
fun dbToLinear(gainDb: Float): Float = 10f.pow(gainDb / DB_PER_DECADE)

/** The gain a layer plays [sample] at: its calibrated gain × [dbToLinear] of the owner's gainDb. */
fun layerGain(sample: SampleClip): Float = sample.gain * dbToLinear(sample.gainDb)

/** Whole semitones a recording is shifted to sound at the pad's note. */
fun shiftSemitones(soundingMidi: Int, recordedMidi: Int): Int = soundingMidi - recordedMidi

/** The sample a hit at [layer] (HitStrength LOUD, MEDIUM, SOFT) plays: in a two-layer bank, medium plays soft. */
fun PadDefinition.sampleFor(layer: Int): SampleClip =
    when (layer) {
        HitStrength.LOUD -> loud
        HitStrength.MEDIUM -> medium
        else -> soft
    }

/**
 * The bank's distinct sample files in first-use order (pad by pad, loud to soft), each with its facts: each is decoded and registered
 * once.
 */
// Pads share recordings (a C4 pad plays the A3 recording shifted), so a file can serve several layout entries.
fun bankFiles(bank: BankDefinition): List<SampleClip> {
    val files = ArrayList<SampleClip>()
    for (pad in bank.pads) {
        for (layer in 0 until LAYERS_PER_PAD) {
            val sample = pad.sampleFor(layer)
            if (files.none { it.file == sample.file }) files.add(sample)
        }
    }
    return files
}

/** True when the decoded clip's header facts (its file's frames, before the trims) are the manifest's. */
fun headerMatches(sample: SampleClip, sampleRate: Int, bits: Int, channels: Int, frames: Int): Boolean =
    sampleRate == sample.sampleRate && bits == sample.bits && channels == sample.channels && frames == sample.frames
