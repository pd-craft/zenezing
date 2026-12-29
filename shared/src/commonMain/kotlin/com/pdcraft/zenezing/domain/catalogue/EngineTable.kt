// The engine parameter table, kept by hand. C++ twin, changed in the same commit: engine/chain/chain_definition.h (same
// ids, lanes, start values and fingerprint; each side's fingerprint test rejects a one-sided edit).
package com.pdcraft.zenezing.domain.catalogue

import kotlin.jvm.JvmInline

/** An engine parameter: the id of the engine's setParam(id, lane, value), unwrapped only at the JNI seam. */
@JvmInline
value class EngineParameterId(val value: Int)

/** The engine parameters, in engine units; the engine's chain definition holds the same numbers. */
object EngineParameter {
    /** ms */
    val DELAY_TIME = EngineParameterId(0)
    /** fraction */
    val DELAY_FEEDBACK = EngineParameterId(1)
    /** fraction */
    val DELAY_MIX = EngineParameterId(2)
    /** fraction */
    val DELAY_TONE = EngineParameterId(3)
    /** choice 0 tape, 1 ping-pong */
    val DELAY_MODE = EngineParameterId(4)
    /** fraction */
    val REVERB_SIZE = EngineParameterId(5)
    /** s */
    val REVERB_DECAY = EngineParameterId(6)
    /** ms */
    val REVERB_PRE_DELAY = EngineParameterId(7)
    /** fraction */
    val REVERB_TONE = EngineParameterId(8)
    /** fraction */
    val REVERB_MIX = EngineParameterId(9)
    /** choice 0 off, 1 on */
    val REVERB_FREEZE = EngineParameterId(10)
    /** fraction */
    val SHIMMER_AMOUNT = EngineParameterId(11)
    /** Hz, 9 lanes */
    val FILTER_CUTOFF = EngineParameterId(12)
    /** Q, 9 lanes */
    val FILTER_RESONANCE = EngineParameterId(13)
    /** choice 0 manual, 1 swell */
    val FILTER_SWELL = EngineParameterId(14)
    /** fraction, 9 lanes */
    val DISTORTION_DRIVE = EngineParameterId(15)
    /** fraction */
    val DISTORTION_TONE = EngineParameterId(16)
    /** fraction */
    val DISTORTION_MIX = EngineParameterId(17)
    /** dB */
    val MASTER_VOLUME = EngineParameterId(18)
    /** fraction */
    val RESONATOR_AMOUNT = EngineParameterId(19)
    /** s */
    val RESONATOR_DECAY = EngineParameterId(20)
    /** Hz */
    val CHORUS_RATE = EngineParameterId(21)
    /** fraction */
    val CHORUS_DEPTH = EngineParameterId(22)
    /** fraction */
    val CHORUS_MIX = EngineParameterId(23)
    /** fraction */
    val LOFI_WOBBLE = EngineParameterId(24)
    /** fraction */
    val LOFI_NOISE = EngineParameterId(25)
    /** fraction */
    val LOFI_TONE = EngineParameterId(26)
    /** dB */
    val INPUT_EQ_BASS = EngineParameterId(27)
    /** dB */
    val INPUT_EQ_MID = EngineParameterId(28)
    /** dB */
    val INPUT_EQ_TREBLE = EngineParameterId(29)
    /** dB */
    val OUTPUT_EQ_BASS = EngineParameterId(30)
    /** dB */
    val OUTPUT_EQ_MID = EngineParameterId(31)
    /** dB */
    val OUTPUT_EQ_TREBLE = EngineParameterId(32)
    /** dB */
    val COMPRESSOR_THRESHOLD = EngineParameterId(33)
    /** ratio */
    val COMPRESSOR_RATIO = EngineParameterId(34)
    /** dB */
    val COMPRESSOR_MAKEUP = EngineParameterId(35)
    /** fraction */
    val COMPRESSOR_SIDECHAIN = EngineParameterId(36)
    /** s */
    val COMPRESSOR_ATTACK = EngineParameterId(37)
    /** s */
    val COMPRESSOR_RELEASE = EngineParameterId(38)
    /** choice 0 off, 1 on */
    val LOW_CUT = EngineParameterId(39)
    /** dB the ceiling lies below 0 dBFS, 0 = off */
    val LIMITER = EngineParameterId(40)
    /** s, 0 = off */
    val DAMPING = EngineParameterId(41)
    /** ms, 0 = off */
    val CHOKE = EngineParameterId(42)
    /** Hz, 0 = that resonator off, 9 lanes */
    val RESONATOR_TUNE = EngineParameterId(43)
    /** ratio, latched per note */
    val MASTER_PITCH_SHIFT = EngineParameterId(44)
    /** ratio, live smoothed */
    val MASTER_FINE_TUNE = EngineParameterId(45)
    /** count 1, 4 or 9: the pad buses new notes go to */
    val PAD_BUSES = EngineParameterId(46)
    /** choice 0 fade, 1 hold a third, 2 hold two thirds, latched per note */
    val DAMPING_CURVE = EngineParameterId(47)
    const val COUNT = 48
}

/** How a row value becomes an engine value ([engineValue]). */
enum class EngineValueMap {
    Identity,
    Fraction,
    ResonanceQ,
    MsToSeconds,
    CompressorThreshold,
    CompressorRatio,
    CompressorMakeup,
    CompressorSidechain,
    PadBusCount,
    LimiterDepthDb,
}

/** An engine parameter a catalogue row drives, and the map of the row value onto it. */
data class EngineTarget(val parameter: EngineParameterId, val map: EngineValueMap)

object EngineTable {
    /** Lanes per engine parameter: one per pad for a pad parameter, else 1. */
    val lanes: IntArray =
        intArrayOf(
            1, 1, 1, 1, 1, 1, 1, 1, 1, 1, 1, 1, 9, 9, 1, 9, 1, 1, 1, 1, 1, 1,
            1, 1, 1, 1, 1, 1, 1, 1, 1, 1, 1, 1, 1, 1, 1, 1, 1, 1, 1, 1, 1, 9,
            1, 1, 1, 1,
        )

    /** Start value of each engine parameter (every lane): its row default through the row's map, else the chain's own value. */
    val startValues: FloatArray = floatArrayOf(
        500.0f, // DelayTime
        0.5f, // DelayFeedback
        0.0f, // DelayMix
        1.0f, // DelayTone
        0.0f, // DelayMode
        0.5f, // ReverbSize
        2.0f, // ReverbDecay
        20.0f, // ReverbPreDelay
        1.0f, // ReverbTone
        0.0f, // ReverbMix
        0.0f, // ReverbFreeze
        0.0f, // ShimmerAmount
        22000.0f, // FilterCutoff
        1.0f, // FilterResonance
        0.0f, // FilterSwell
        0.0f, // DistortionDrive
        1.0f, // DistortionTone
        1.0f, // DistortionMix
        2.0f, // MasterVolume
        0.0f, // ResonatorAmount
        4.0f, // ResonatorDecay
        0.8f, // ChorusRate
        0.5f, // ChorusDepth
        0.0f, // ChorusMix
        0.0f, // LoFiWobble
        0.0f, // LoFiNoise
        1.0f, // LoFiTone
        0.0f, // InputEqBass
        0.0f, // InputEqMid
        0.0f, // InputEqTreble
        0.0f, // OutputEqBass
        0.0f, // OutputEqMid
        6.0f, // OutputEqTreble
        0.0f, // CompressorThreshold
        1.0f, // CompressorRatio
        0.0f, // CompressorMakeup
        0.0f, // CompressorSidechain
        0.01f, // CompressorAttack
        0.15f, // CompressorRelease
        0.0f, // LowCut
        6.0f, // Limiter
        0.0f, // Damping
        0.0f, // Choke
        0.0f, // ResonatorTune
        1.0f, // MasterPitchShift
        1.0f, // MasterFineTune
        1.0f, // PadBuses
        1.0f, // DampingCurve
    )

    /** The engine parameters each catalogue key drives. */
    val targets: Map<String, List<EngineTarget>> = mapOf(
        "delay.time" to listOf(EngineTarget(EngineParameter.DELAY_TIME, EngineValueMap.Identity)),
        "delay.feedback" to listOf(EngineTarget(EngineParameter.DELAY_FEEDBACK, EngineValueMap.Fraction)),
        "delay.mix" to listOf(EngineTarget(EngineParameter.DELAY_MIX, EngineValueMap.Fraction)),
        "delay.tone" to listOf(EngineTarget(EngineParameter.DELAY_TONE, EngineValueMap.Fraction)),
        "delay.mode" to listOf(EngineTarget(EngineParameter.DELAY_MODE, EngineValueMap.Identity)),
        "reverb.size" to listOf(EngineTarget(EngineParameter.REVERB_SIZE, EngineValueMap.Fraction)),
        "reverb.decay" to listOf(EngineTarget(EngineParameter.REVERB_DECAY, EngineValueMap.Identity)),
        "reverb.predelay" to listOf(EngineTarget(EngineParameter.REVERB_PRE_DELAY, EngineValueMap.Identity)),
        "reverb.tone" to listOf(EngineTarget(EngineParameter.REVERB_TONE, EngineValueMap.Fraction)),
        "reverb.mix" to listOf(EngineTarget(EngineParameter.REVERB_MIX, EngineValueMap.Fraction)),
        "reverb.freeze" to listOf(EngineTarget(EngineParameter.REVERB_FREEZE, EngineValueMap.Identity)),
        "shimmer.amount" to listOf(EngineTarget(EngineParameter.SHIMMER_AMOUNT, EngineValueMap.Fraction)),
        "filter.cutoff" to listOf(EngineTarget(EngineParameter.FILTER_CUTOFF, EngineValueMap.Identity)),
        "filter.resonance" to listOf(EngineTarget(EngineParameter.FILTER_RESONANCE, EngineValueMap.ResonanceQ)),
        "filter.mode" to listOf(EngineTarget(EngineParameter.FILTER_SWELL, EngineValueMap.Identity)),
        "distortion.drive" to listOf(EngineTarget(EngineParameter.DISTORTION_DRIVE, EngineValueMap.Fraction)),
        "distortion.tone" to listOf(EngineTarget(EngineParameter.DISTORTION_TONE, EngineValueMap.Fraction)),
        "distortion.mix" to listOf(EngineTarget(EngineParameter.DISTORTION_MIX, EngineValueMap.Fraction)),
        "master.volume" to listOf(EngineTarget(EngineParameter.MASTER_VOLUME, EngineValueMap.Identity)),
        "resonator.amount" to listOf(EngineTarget(EngineParameter.RESONATOR_AMOUNT, EngineValueMap.Fraction)),
        "resonator.decay" to listOf(EngineTarget(EngineParameter.RESONATOR_DECAY, EngineValueMap.Identity)),
        "chorus.rate" to listOf(EngineTarget(EngineParameter.CHORUS_RATE, EngineValueMap.Identity)),
        "chorus.depth" to listOf(EngineTarget(EngineParameter.CHORUS_DEPTH, EngineValueMap.Fraction)),
        "chorus.mix" to listOf(EngineTarget(EngineParameter.CHORUS_MIX, EngineValueMap.Fraction)),
        "lofi.wobble" to listOf(EngineTarget(EngineParameter.LOFI_WOBBLE, EngineValueMap.Fraction)),
        "lofi.noise" to listOf(EngineTarget(EngineParameter.LOFI_NOISE, EngineValueMap.Fraction)),
        "lofi.tone" to listOf(EngineTarget(EngineParameter.LOFI_TONE, EngineValueMap.Fraction)),
        "eq.in.bass" to listOf(EngineTarget(EngineParameter.INPUT_EQ_BASS, EngineValueMap.Identity)),
        "eq.in.mid" to listOf(EngineTarget(EngineParameter.INPUT_EQ_MID, EngineValueMap.Identity)),
        "eq.in.treble" to listOf(EngineTarget(EngineParameter.INPUT_EQ_TREBLE, EngineValueMap.Identity)),
        "eq.out.bass" to listOf(EngineTarget(EngineParameter.OUTPUT_EQ_BASS, EngineValueMap.Identity)),
        "eq.out.mid" to listOf(EngineTarget(EngineParameter.OUTPUT_EQ_MID, EngineValueMap.Identity)),
        "eq.out.treble" to listOf(EngineTarget(EngineParameter.OUTPUT_EQ_TREBLE, EngineValueMap.Identity)),
        "compressor.amount" to listOf(
            EngineTarget(EngineParameter.COMPRESSOR_THRESHOLD, EngineValueMap.CompressorThreshold),
            EngineTarget(EngineParameter.COMPRESSOR_RATIO, EngineValueMap.CompressorRatio),
            EngineTarget(EngineParameter.COMPRESSOR_MAKEUP, EngineValueMap.CompressorMakeup),
            EngineTarget(EngineParameter.COMPRESSOR_SIDECHAIN, EngineValueMap.CompressorSidechain),
        ),
        "compressor.attack" to listOf(EngineTarget(EngineParameter.COMPRESSOR_ATTACK, EngineValueMap.MsToSeconds)),
        "compressor.release" to listOf(EngineTarget(EngineParameter.COMPRESSOR_RELEASE, EngineValueMap.MsToSeconds)),
        "output.lowcut" to listOf(EngineTarget(EngineParameter.LOW_CUT, EngineValueMap.Identity)),
        "output.limiter" to listOf(EngineTarget(EngineParameter.LIMITER, EngineValueMap.LimiterDepthDb)),
        "input.damping" to listOf(EngineTarget(EngineParameter.DAMPING, EngineValueMap.Identity)),
        "input.damping_curve" to listOf(EngineTarget(EngineParameter.DAMPING_CURVE, EngineValueMap.Identity)),
        "input.choke" to listOf(EngineTarget(EngineParameter.CHOKE, EngineValueMap.Identity)),
        "input.pad_buses" to listOf(EngineTarget(EngineParameter.PAD_BUSES, EngineValueMap.PadBusCount)),
    )

    /** FNV-1a 64: [EngineParameter.COUNT], then per id its name, a 0 byte, its lanes and start value bits (EngineTableTests). */
    const val FINGERPRINT: ULong = 0xe795af78a22289f6uL
}
