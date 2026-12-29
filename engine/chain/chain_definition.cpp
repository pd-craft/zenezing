// The instrument's chain and the engine parameter table, kept by hand (chain/chain_definition.h). Kotlin twin:
// shared/src/commonMain/kotlin/com/pdcraft/zenezing/domain/catalogue/EngineTable.kt.
#include "chain/chain_definition.h"

#include <array>

namespace zenezing::chain {

namespace {

// Kernel parameter ids of each effect's slots, in the slot order each effect reads.
constexpr std::array<int32_t, 101> kSlots = {
    2,  // 0: pad bus 0, PitchShifter
    3, 4,  // 1: pad bus 0, Lowpass
    5, 6, 7,  // 3: pad bus 0, Distortion
    10,  // 6: pad bus 1, PitchShifter
    11, 12,  // 7: pad bus 1, Lowpass
    13, 6, 7,  // 9: pad bus 1, Distortion
    16,  // 12: pad bus 2, PitchShifter
    17, 18,  // 13: pad bus 2, Lowpass
    19, 6, 7,  // 15: pad bus 2, Distortion
    22,  // 18: pad bus 3, PitchShifter
    23, 24,  // 19: pad bus 3, Lowpass
    25, 6, 7,  // 21: pad bus 3, Distortion
    28,  // 24: pad bus 4, PitchShifter
    29, 30,  // 25: pad bus 4, Lowpass
    31, 6, 7,  // 27: pad bus 4, Distortion
    34,  // 30: pad bus 5, PitchShifter
    35, 36,  // 31: pad bus 5, Lowpass
    37, 6, 7,  // 33: pad bus 5, Distortion
    40,  // 36: pad bus 6, PitchShifter
    41, 42,  // 37: pad bus 6, Lowpass
    43, 6, 7,  // 39: pad bus 6, Distortion
    46,  // 42: pad bus 7, PitchShifter
    47, 48,  // 43: pad bus 7, Lowpass
    49, 6, 7,  // 45: pad bus 7, Distortion
    52,  // 48: pad bus 8, PitchShifter
    53, 54,  // 49: pad bus 8, Lowpass
    55, 6, 7,  // 51: pad bus 8, Distortion
    58, 59, 60,  // 54: output bus, ThreeBandEq
    61, 62, 63,  // 57: output bus, LoFi
    64, 6, 7,  // 60: output bus, Distortion
    65, 66, 67, 68, 69, 70,  // 63: output bus, Echo
    71, 72, 73,  // 69: output bus, Chorus
    74,  // 72: output bus, PitchShifter
    75, 76, 77, 78, 79, 80, 81, 82, 83, 84, 85,  // 73: output bus, Resonator
    86, 87, 88, 89, 90, 91, 92,  // 84: output bus, Reverb
    93, 94, 95,  // 91: output bus, ThreeBandEq
    96, 97, 98, 99, 100, 101, 102,  // 94: output bus, DuckVolume
};

constexpr std::array<EffectDefinition, 47> kEffects = {{
    {EffectKind::Attenuation, nullptr, 0},  // pad bus 0
    {EffectKind::PitchShifter, kSlots.data() + 0, 1},  // pad bus 0
    {EffectKind::Lowpass, kSlots.data() + 1, 2},  // pad bus 0
    {EffectKind::Distortion, kSlots.data() + 3, 3},  // pad bus 0
    {EffectKind::Attenuation, nullptr, 0},  // pad bus 1
    {EffectKind::PitchShifter, kSlots.data() + 6, 1},  // pad bus 1
    {EffectKind::Lowpass, kSlots.data() + 7, 2},  // pad bus 1
    {EffectKind::Distortion, kSlots.data() + 9, 3},  // pad bus 1
    {EffectKind::Attenuation, nullptr, 0},  // pad bus 2
    {EffectKind::PitchShifter, kSlots.data() + 12, 1},  // pad bus 2
    {EffectKind::Lowpass, kSlots.data() + 13, 2},  // pad bus 2
    {EffectKind::Distortion, kSlots.data() + 15, 3},  // pad bus 2
    {EffectKind::Attenuation, nullptr, 0},  // pad bus 3
    {EffectKind::PitchShifter, kSlots.data() + 18, 1},  // pad bus 3
    {EffectKind::Lowpass, kSlots.data() + 19, 2},  // pad bus 3
    {EffectKind::Distortion, kSlots.data() + 21, 3},  // pad bus 3
    {EffectKind::Attenuation, nullptr, 0},  // pad bus 4
    {EffectKind::PitchShifter, kSlots.data() + 24, 1},  // pad bus 4
    {EffectKind::Lowpass, kSlots.data() + 25, 2},  // pad bus 4
    {EffectKind::Distortion, kSlots.data() + 27, 3},  // pad bus 4
    {EffectKind::Attenuation, nullptr, 0},  // pad bus 5
    {EffectKind::PitchShifter, kSlots.data() + 30, 1},  // pad bus 5
    {EffectKind::Lowpass, kSlots.data() + 31, 2},  // pad bus 5
    {EffectKind::Distortion, kSlots.data() + 33, 3},  // pad bus 5
    {EffectKind::Attenuation, nullptr, 0},  // pad bus 6
    {EffectKind::PitchShifter, kSlots.data() + 36, 1},  // pad bus 6
    {EffectKind::Lowpass, kSlots.data() + 37, 2},  // pad bus 6
    {EffectKind::Distortion, kSlots.data() + 39, 3},  // pad bus 6
    {EffectKind::Attenuation, nullptr, 0},  // pad bus 7
    {EffectKind::PitchShifter, kSlots.data() + 42, 1},  // pad bus 7
    {EffectKind::Lowpass, kSlots.data() + 43, 2},  // pad bus 7
    {EffectKind::Distortion, kSlots.data() + 45, 3},  // pad bus 7
    {EffectKind::Attenuation, nullptr, 0},  // pad bus 8
    {EffectKind::PitchShifter, kSlots.data() + 48, 1},  // pad bus 8
    {EffectKind::Lowpass, kSlots.data() + 49, 2},  // pad bus 8
    {EffectKind::Distortion, kSlots.data() + 51, 3},  // pad bus 8
    {EffectKind::Attenuation, nullptr, 0},  // output bus
    {EffectKind::ThreeBandEq, kSlots.data() + 54, 3},  // output bus
    {EffectKind::LoFi, kSlots.data() + 57, 3},  // output bus
    {EffectKind::Distortion, kSlots.data() + 60, 3},  // output bus
    {EffectKind::Echo, kSlots.data() + 63, 6},  // output bus
    {EffectKind::Chorus, kSlots.data() + 69, 3},  // output bus
    {EffectKind::PitchShifter, kSlots.data() + 72, 1},  // output bus
    {EffectKind::Resonator, kSlots.data() + 73, 11},  // output bus
    {EffectKind::Reverb, kSlots.data() + 84, 7},  // output bus
    {EffectKind::ThreeBandEq, kSlots.data() + 91, 3},  // output bus
    {EffectKind::DuckVolume, kSlots.data() + 94, 7},  // output bus
}};

// parent, volume, pitch, is_output, pad, effects, effect_count
constexpr std::array<BusDefinition, 10> kBuses = {{
    {9, 0, 1, false, true, kEffects.data() + 0, 4},  // pad bus 0
    {9, 8, 9, false, true, kEffects.data() + 4, 4},  // pad bus 1
    {9, 14, 15, false, true, kEffects.data() + 8, 4},  // pad bus 2
    {9, 20, 21, false, true, kEffects.data() + 12, 4},  // pad bus 3
    {9, 26, 27, false, true, kEffects.data() + 16, 4},  // pad bus 4
    {9, 32, 33, false, true, kEffects.data() + 20, 4},  // pad bus 5
    {9, 38, 39, false, true, kEffects.data() + 24, 4},  // pad bus 6
    {9, 44, 45, false, true, kEffects.data() + 28, 4},  // pad bus 7
    {9, 50, 51, false, true, kEffects.data() + 32, 4},  // pad bus 8
    {-1, 56, 57, true, false, kEffects.data() + 36, 11},  // output bus
}};

// Start values: a parameter a catalogue row drives starts at the row default in engine units; the rest are
// the chain's own constants.
constexpr std::array<float, 110> kInitialValues = {
    0.0f,  // 0: pad bus 0 volume (dB), constant
    1.0f,  // 1: pad bus 0 pitch (ratio), constant
    1.0f,  // 2: pad bus 0 PitchShifter slot 0, constant
    22000.0f,  // 3: FilterCutoff lane 0
    1.0f,  // 4: FilterResonance lane 0
    0.0f,  // 5: DistortionDrive lane 0
    1.0f,  // 6: DistortionTone
    1.0f,  // 7: DistortionMix
    0.0f,  // 8: pad bus 1 volume (dB), constant
    1.0f,  // 9: pad bus 1 pitch (ratio), constant
    1.0f,  // 10: pad bus 1 PitchShifter slot 0, constant
    22000.0f,  // 11: FilterCutoff lane 1
    1.0f,  // 12: FilterResonance lane 1
    0.0f,  // 13: DistortionDrive lane 1
    0.0f,  // 14: pad bus 2 volume (dB), constant
    1.0f,  // 15: pad bus 2 pitch (ratio), constant
    1.0f,  // 16: pad bus 2 PitchShifter slot 0, constant
    22000.0f,  // 17: FilterCutoff lane 2
    1.0f,  // 18: FilterResonance lane 2
    0.0f,  // 19: DistortionDrive lane 2
    0.0f,  // 20: pad bus 3 volume (dB), constant
    1.0f,  // 21: pad bus 3 pitch (ratio), constant
    1.0f,  // 22: pad bus 3 PitchShifter slot 0, constant
    22000.0f,  // 23: FilterCutoff lane 3
    1.0f,  // 24: FilterResonance lane 3
    0.0f,  // 25: DistortionDrive lane 3
    0.0f,  // 26: pad bus 4 volume (dB), constant
    1.0f,  // 27: pad bus 4 pitch (ratio), constant
    1.0f,  // 28: pad bus 4 PitchShifter slot 0, constant
    22000.0f,  // 29: FilterCutoff lane 4
    1.0f,  // 30: FilterResonance lane 4
    0.0f,  // 31: DistortionDrive lane 4
    0.0f,  // 32: pad bus 5 volume (dB), constant
    1.0f,  // 33: pad bus 5 pitch (ratio), constant
    1.0f,  // 34: pad bus 5 PitchShifter slot 0, constant
    22000.0f,  // 35: FilterCutoff lane 5
    1.0f,  // 36: FilterResonance lane 5
    0.0f,  // 37: DistortionDrive lane 5
    0.0f,  // 38: pad bus 6 volume (dB), constant
    1.0f,  // 39: pad bus 6 pitch (ratio), constant
    1.0f,  // 40: pad bus 6 PitchShifter slot 0, constant
    22000.0f,  // 41: FilterCutoff lane 6
    1.0f,  // 42: FilterResonance lane 6
    0.0f,  // 43: DistortionDrive lane 6
    0.0f,  // 44: pad bus 7 volume (dB), constant
    1.0f,  // 45: pad bus 7 pitch (ratio), constant
    1.0f,  // 46: pad bus 7 PitchShifter slot 0, constant
    22000.0f,  // 47: FilterCutoff lane 7
    1.0f,  // 48: FilterResonance lane 7
    0.0f,  // 49: DistortionDrive lane 7
    0.0f,  // 50: pad bus 8 volume (dB), constant
    1.0f,  // 51: pad bus 8 pitch (ratio), constant
    1.0f,  // 52: pad bus 8 PitchShifter slot 0, constant
    22000.0f,  // 53: FilterCutoff lane 8
    1.0f,  // 54: FilterResonance lane 8
    0.0f,  // 55: DistortionDrive lane 8
    2.0f,  // 56: MasterVolume
    1.0f,  // 57: MasterFineTune
    0.0f,  // 58: InputEqBass
    0.0f,  // 59: InputEqMid
    0.0f,  // 60: InputEqTreble
    0.0f,  // 61: LoFiWobble
    0.0f,  // 62: LoFiNoise
    1.0f,  // 63: LoFiTone
    0.0f,  // 64: output bus Distortion slot 0, constant
    500.0f,  // 65: DelayTime
    0.5f,  // 66: DelayFeedback
    1.0f,  // 67: output bus Echo slot 2, constant
    0.0f,  // 68: DelayMix
    1.0f,  // 69: DelayTone
    0.0f,  // 70: DelayMode
    0.8f,  // 71: ChorusRate
    0.5f,  // 72: ChorusDepth
    0.0f,  // 73: ChorusMix
    1.0f,  // 74: MasterPitchShift
    0.0f,  // 75: ResonatorAmount
    4.0f,  // 76: ResonatorDecay
    0.0f,  // 77: ResonatorTune lane 0
    0.0f,  // 78: ResonatorTune lane 1
    0.0f,  // 79: ResonatorTune lane 2
    0.0f,  // 80: ResonatorTune lane 3
    0.0f,  // 81: ResonatorTune lane 4
    0.0f,  // 82: ResonatorTune lane 5
    0.0f,  // 83: ResonatorTune lane 6
    0.0f,  // 84: ResonatorTune lane 7
    0.0f,  // 85: ResonatorTune lane 8
    0.5f,  // 86: ReverbSize
    2.0f,  // 87: ReverbDecay
    20.0f,  // 88: ReverbPreDelay
    1.0f,  // 89: ReverbTone
    0.0f,  // 90: ReverbMix
    0.0f,  // 91: ReverbFreeze
    0.0f,  // 92: ShimmerAmount
    0.0f,  // 93: OutputEqBass
    0.0f,  // 94: OutputEqMid
    6.0f,  // 95: OutputEqTreble
    0.0f,  // 96: CompressorThreshold
    1.0f,  // 97: CompressorRatio
    0.01f,  // 98: CompressorAttack
    0.15f,  // 99: CompressorRelease
    0.0f,  // 100: CompressorMakeup
    10.0f,  // 101: output bus DuckVolume slot 5, constant
    0.0f,  // 102: CompressorSidechain
    0.0f,  // 103: FilterSwell
    0.0f,  // 104: LowCut
    6.0f,  // 105: Limiter
    0.0f,  // 106: Damping
    0.0f,  // 107: Choke
    1.0f,  // 108: PadBuses
    1.0f,  // 109: DampingCurve
};

// Kernel parameter of each engine parameter's lanes; parameter i owns entries kLaneStart[i] to kLaneStart[i + 1].
constexpr std::array<int32_t, 80> kLaneParameters = {
    65,  // DelayTime
    66,  // DelayFeedback
    68,  // DelayMix
    69,  // DelayTone
    70,  // DelayMode
    86,  // ReverbSize
    87,  // ReverbDecay
    88,  // ReverbPreDelay
    89,  // ReverbTone
    90,  // ReverbMix
    91,  // ReverbFreeze
    92,  // ShimmerAmount
    3, 11, 17, 23, 29, 35, 41, 47, 53,  // FilterCutoff
    4, 12, 18, 24, 30, 36, 42, 48, 54,  // FilterResonance
    103,  // FilterSwell
    5, 13, 19, 25, 31, 37, 43, 49, 55,  // DistortionDrive
    6,  // DistortionTone
    7,  // DistortionMix
    56,  // MasterVolume
    75,  // ResonatorAmount
    76,  // ResonatorDecay
    71,  // ChorusRate
    72,  // ChorusDepth
    73,  // ChorusMix
    61,  // LoFiWobble
    62,  // LoFiNoise
    63,  // LoFiTone
    58,  // InputEqBass
    59,  // InputEqMid
    60,  // InputEqTreble
    93,  // OutputEqBass
    94,  // OutputEqMid
    95,  // OutputEqTreble
    96,  // CompressorThreshold
    97,  // CompressorRatio
    100,  // CompressorMakeup
    102,  // CompressorSidechain
    98,  // CompressorAttack
    99,  // CompressorRelease
    104,  // LowCut
    105,  // Limiter
    106,  // Damping
    107,  // Choke
    77, 78, 79, 80, 81, 82, 83, 84, 85,  // ResonatorTune
    74,  // MasterPitchShift
    57,  // MasterFineTune
    108,  // PadBuses
    109,  // DampingCurve
};
constexpr std::array<int32_t, 49> kLaneStart = {
    0, 1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11, 12, 21, 30, 31,
    40, 41, 42, 43, 44, 45, 46, 47, 48, 49, 50, 51, 52, 53, 54, 55,
    56, 57, 58, 59, 60, 61, 62, 63, 64, 65, 66, 67, 76, 77, 78, 79,
    80,
};

constexpr MixerDefinition kDefinition{
    kBuses.data(),
    10,
    kInitialValues.data(),
    110,
    4,  // shared_lowpass_resonance
    103,  // swell
    61,  // wobble
    104,  // low_cut
    105,  // limiter
    106,  // damping
    107,  // choke
    108,  // pad_buses
    109,  // damping_curve
};

}  // namespace

const MixerDefinition& definition() noexcept { return kDefinition; }

int32_t lane_count(int32_t id) noexcept [[clang::nonblocking]] {
    return id >= 0 && id < kEngineParameterCount ? kLaneStart[id + 1] - kLaneStart[id] : 0;
}

int32_t kernel_parameter(int32_t id, int32_t lane) noexcept [[clang::nonblocking]] {
    return lane >= 0 && lane < lane_count(id) ? kLaneParameters[kLaneStart[id] + lane] : kNoParameter;
}

}  // namespace zenezing::chain
