// The instrument's chain and the engine parameter table, kept by hand (chain/chain_definition.h). Kotlin twin:
// shared/src/commonMain/kotlin/com/pdcraft/zenezing/domain/catalogue/EngineTable.kt.
#include "chain/chain_definition.h"

#include <array>

namespace zenezing::chain {

namespace {

// Kernel parameter ids of each effect's slots, in the slot order each effect reads.
constexpr std::array<int32_t, 141> kSlots = {
    2, 3, 4, 5,  // 0: pad bus 0, PitchShifter
    6, 7,  // 4: pad bus 0, Lowpass
    8, 9, 10,  // 6: pad bus 0, Distortion
    13, 14, 15, 16,  // 9: pad bus 1, PitchShifter
    17, 18,  // 13: pad bus 1, Lowpass
    19, 9, 10,  // 15: pad bus 1, Distortion
    22, 23, 24, 25,  // 18: pad bus 2, PitchShifter
    26, 27,  // 22: pad bus 2, Lowpass
    28, 9, 10,  // 24: pad bus 2, Distortion
    31, 32, 33, 34,  // 27: pad bus 3, PitchShifter
    35, 36,  // 31: pad bus 3, Lowpass
    37, 9, 10,  // 33: pad bus 3, Distortion
    40, 41, 42, 43,  // 36: pad bus 4, PitchShifter
    44, 45,  // 40: pad bus 4, Lowpass
    46, 9, 10,  // 42: pad bus 4, Distortion
    49, 50, 51, 52,  // 45: pad bus 5, PitchShifter
    53, 54,  // 49: pad bus 5, Lowpass
    55, 9, 10,  // 51: pad bus 5, Distortion
    58, 59, 60, 61,  // 54: pad bus 6, PitchShifter
    62, 63,  // 58: pad bus 6, Lowpass
    64, 9, 10,  // 60: pad bus 6, Distortion
    67, 68, 69, 70,  // 63: pad bus 7, PitchShifter
    71, 72,  // 67: pad bus 7, Lowpass
    73, 9, 10,  // 69: pad bus 7, Distortion
    76, 77, 78, 79,  // 72: pad bus 8, PitchShifter
    80, 81,  // 76: pad bus 8, Lowpass
    82, 9, 10,  // 78: pad bus 8, Distortion
    85, 86, 87,  // 81: output bus, ThreeBandEq
    88, 89, 90,  // 84: output bus, LoFi
    91, 9, 10,  // 87: output bus, Distortion
    92, 93, 94, 95, 96, 97, 98,  // 90: output bus, Echo
    99, 100, 101, 102, 103, 104, 105, 106,  // 97: output bus, Chorus
    107, 108, 109, 110,  // 105: output bus, PitchShifter
    111, 112, 113, 114, 115, 116, 117, 118, 119, 120, 121,  // 109: output bus, Resonator
    122, 123, 124, 125, 126, 127, 128,  // 120: output bus, Reverb
    129, 130, 131,  // 127: output bus, ThreeBandEq
    132, 133, 134, 135,  // 130: output bus, Compressor
    136, 137, 138, 139, 140, 141, 142,  // 134: output bus, DuckVolume
};

constexpr std::array<EffectDefinition, 48> kEffects = {{
    {EffectKind::Attenuation, nullptr, 0, kNoParameter, false, false},  // pad bus 0
    {EffectKind::PitchShifter, kSlots.data() + 0, 4, kNoParameter, false, false},  // pad bus 0
    {EffectKind::Lowpass, kSlots.data() + 4, 2, kNoParameter, false, false},  // pad bus 0
    {EffectKind::Distortion, kSlots.data() + 6, 3, kNoParameter, false, false},  // pad bus 0
    {EffectKind::Attenuation, nullptr, 0, kNoParameter, false, false},  // pad bus 1
    {EffectKind::PitchShifter, kSlots.data() + 9, 4, kNoParameter, false, false},  // pad bus 1
    {EffectKind::Lowpass, kSlots.data() + 13, 2, kNoParameter, false, false},  // pad bus 1
    {EffectKind::Distortion, kSlots.data() + 15, 3, kNoParameter, false, false},  // pad bus 1
    {EffectKind::Attenuation, nullptr, 0, kNoParameter, false, false},  // pad bus 2
    {EffectKind::PitchShifter, kSlots.data() + 18, 4, kNoParameter, false, false},  // pad bus 2
    {EffectKind::Lowpass, kSlots.data() + 22, 2, kNoParameter, false, false},  // pad bus 2
    {EffectKind::Distortion, kSlots.data() + 24, 3, kNoParameter, false, false},  // pad bus 2
    {EffectKind::Attenuation, nullptr, 0, kNoParameter, false, false},  // pad bus 3
    {EffectKind::PitchShifter, kSlots.data() + 27, 4, kNoParameter, false, false},  // pad bus 3
    {EffectKind::Lowpass, kSlots.data() + 31, 2, kNoParameter, false, false},  // pad bus 3
    {EffectKind::Distortion, kSlots.data() + 33, 3, kNoParameter, false, false},  // pad bus 3
    {EffectKind::Attenuation, nullptr, 0, kNoParameter, false, false},  // pad bus 4
    {EffectKind::PitchShifter, kSlots.data() + 36, 4, kNoParameter, false, false},  // pad bus 4
    {EffectKind::Lowpass, kSlots.data() + 40, 2, kNoParameter, false, false},  // pad bus 4
    {EffectKind::Distortion, kSlots.data() + 42, 3, kNoParameter, false, false},  // pad bus 4
    {EffectKind::Attenuation, nullptr, 0, kNoParameter, false, false},  // pad bus 5
    {EffectKind::PitchShifter, kSlots.data() + 45, 4, kNoParameter, false, false},  // pad bus 5
    {EffectKind::Lowpass, kSlots.data() + 49, 2, kNoParameter, false, false},  // pad bus 5
    {EffectKind::Distortion, kSlots.data() + 51, 3, kNoParameter, false, false},  // pad bus 5
    {EffectKind::Attenuation, nullptr, 0, kNoParameter, false, false},  // pad bus 6
    {EffectKind::PitchShifter, kSlots.data() + 54, 4, kNoParameter, false, false},  // pad bus 6
    {EffectKind::Lowpass, kSlots.data() + 58, 2, kNoParameter, false, false},  // pad bus 6
    {EffectKind::Distortion, kSlots.data() + 60, 3, kNoParameter, false, false},  // pad bus 6
    {EffectKind::Attenuation, nullptr, 0, kNoParameter, false, false},  // pad bus 7
    {EffectKind::PitchShifter, kSlots.data() + 63, 4, kNoParameter, false, false},  // pad bus 7
    {EffectKind::Lowpass, kSlots.data() + 67, 2, kNoParameter, false, false},  // pad bus 7
    {EffectKind::Distortion, kSlots.data() + 69, 3, kNoParameter, false, false},  // pad bus 7
    {EffectKind::Attenuation, nullptr, 0, kNoParameter, false, false},  // pad bus 8
    {EffectKind::PitchShifter, kSlots.data() + 72, 4, kNoParameter, false, false},  // pad bus 8
    {EffectKind::Lowpass, kSlots.data() + 76, 2, kNoParameter, false, false},  // pad bus 8
    {EffectKind::Distortion, kSlots.data() + 78, 3, kNoParameter, false, false},  // pad bus 8
    {EffectKind::Attenuation, nullptr, 0, kNoParameter, false, false},  // output bus
    {EffectKind::ThreeBandEq, kSlots.data() + 81, 3, kNoParameter, false, false},  // output bus
    {EffectKind::LoFi, kSlots.data() + 84, 3, kNoParameter, false, false},  // output bus
    {EffectKind::Distortion, kSlots.data() + 87, 3, kNoParameter, false, false},  // output bus
    {EffectKind::Echo, kSlots.data() + 90, 7, kNoParameter, false, false},  // output bus
    {EffectKind::Chorus, kSlots.data() + 97, 8, kNoParameter, false, false},  // output bus
    {EffectKind::PitchShifter, kSlots.data() + 105, 4, kNoParameter, false, false},  // output bus
    {EffectKind::Resonator, kSlots.data() + 109, 11, kNoParameter, false, false},  // output bus
    {EffectKind::Reverb, kSlots.data() + 120, 7, kNoParameter, false, false},  // output bus
    {EffectKind::ThreeBandEq, kSlots.data() + 127, 3, kNoParameter, false, false},  // output bus
    {EffectKind::Compressor, kSlots.data() + 130, 4, kNoParameter, false, false},  // output bus
    {EffectKind::DuckVolume, kSlots.data() + 134, 7, kNoParameter, false, false},  // output bus
}};

// parent, volume, pitch, muted, is_output, effects, effect_count
constexpr std::array<BusDefinition, 10> kBuses = {{
    {9, 0, 1, false, false, kEffects.data() + 0, 4},  // pad bus 0
    {9, 11, 12, false, false, kEffects.data() + 4, 4},  // pad bus 1
    {9, 20, 21, false, false, kEffects.data() + 8, 4},  // pad bus 2
    {9, 29, 30, false, false, kEffects.data() + 12, 4},  // pad bus 3
    {9, 38, 39, false, false, kEffects.data() + 16, 4},  // pad bus 4
    {9, 47, 48, false, false, kEffects.data() + 20, 4},  // pad bus 5
    {9, 56, 57, false, false, kEffects.data() + 24, 4},  // pad bus 6
    {9, 65, 66, false, false, kEffects.data() + 28, 4},  // pad bus 7
    {9, 74, 75, false, false, kEffects.data() + 32, 4},  // pad bus 8
    {-1, 83, 84, false, true, kEffects.data() + 36, 12},  // output bus
}};

// Start values: a parameter a catalogue row drives starts at the row default in engine units; the rest are
// the chain's own constants.
constexpr std::array<float, 150> kInitialValues = {
    0.0f,  // 0: pad bus 0 volume (dB), constant
    1.0f,  // 1: pad bus 0 pitch (ratio), constant
    1.0f,  // 2: pad bus 0 PitchShifter slot 0, constant
    256.0f,  // 3: pad bus 0 PitchShifter slot 1, constant
    4.0f,  // 4: pad bus 0 PitchShifter slot 2, constant
    0.0f,  // 5: pad bus 0 PitchShifter slot 3, constant
    22000.0f,  // 6: FilterCutoff lane 0
    1.0f,  // 7: FilterResonance lane 0
    0.0f,  // 8: DistortionDrive lane 0
    1.0f,  // 9: DistortionTone
    1.0f,  // 10: DistortionMix
    0.0f,  // 11: pad bus 1 volume (dB), constant
    1.0f,  // 12: pad bus 1 pitch (ratio), constant
    1.0f,  // 13: pad bus 1 PitchShifter slot 0, constant
    256.0f,  // 14: pad bus 1 PitchShifter slot 1, constant
    4.0f,  // 15: pad bus 1 PitchShifter slot 2, constant
    0.0f,  // 16: pad bus 1 PitchShifter slot 3, constant
    22000.0f,  // 17: FilterCutoff lane 1
    1.0f,  // 18: FilterResonance lane 1
    0.0f,  // 19: DistortionDrive lane 1
    0.0f,  // 20: pad bus 2 volume (dB), constant
    1.0f,  // 21: pad bus 2 pitch (ratio), constant
    1.0f,  // 22: pad bus 2 PitchShifter slot 0, constant
    256.0f,  // 23: pad bus 2 PitchShifter slot 1, constant
    4.0f,  // 24: pad bus 2 PitchShifter slot 2, constant
    0.0f,  // 25: pad bus 2 PitchShifter slot 3, constant
    22000.0f,  // 26: FilterCutoff lane 2
    1.0f,  // 27: FilterResonance lane 2
    0.0f,  // 28: DistortionDrive lane 2
    0.0f,  // 29: pad bus 3 volume (dB), constant
    1.0f,  // 30: pad bus 3 pitch (ratio), constant
    1.0f,  // 31: pad bus 3 PitchShifter slot 0, constant
    256.0f,  // 32: pad bus 3 PitchShifter slot 1, constant
    4.0f,  // 33: pad bus 3 PitchShifter slot 2, constant
    0.0f,  // 34: pad bus 3 PitchShifter slot 3, constant
    22000.0f,  // 35: FilterCutoff lane 3
    1.0f,  // 36: FilterResonance lane 3
    0.0f,  // 37: DistortionDrive lane 3
    0.0f,  // 38: pad bus 4 volume (dB), constant
    1.0f,  // 39: pad bus 4 pitch (ratio), constant
    1.0f,  // 40: pad bus 4 PitchShifter slot 0, constant
    256.0f,  // 41: pad bus 4 PitchShifter slot 1, constant
    4.0f,  // 42: pad bus 4 PitchShifter slot 2, constant
    0.0f,  // 43: pad bus 4 PitchShifter slot 3, constant
    22000.0f,  // 44: FilterCutoff lane 4
    1.0f,  // 45: FilterResonance lane 4
    0.0f,  // 46: DistortionDrive lane 4
    0.0f,  // 47: pad bus 5 volume (dB), constant
    1.0f,  // 48: pad bus 5 pitch (ratio), constant
    1.0f,  // 49: pad bus 5 PitchShifter slot 0, constant
    256.0f,  // 50: pad bus 5 PitchShifter slot 1, constant
    4.0f,  // 51: pad bus 5 PitchShifter slot 2, constant
    0.0f,  // 52: pad bus 5 PitchShifter slot 3, constant
    22000.0f,  // 53: FilterCutoff lane 5
    1.0f,  // 54: FilterResonance lane 5
    0.0f,  // 55: DistortionDrive lane 5
    0.0f,  // 56: pad bus 6 volume (dB), constant
    1.0f,  // 57: pad bus 6 pitch (ratio), constant
    1.0f,  // 58: pad bus 6 PitchShifter slot 0, constant
    256.0f,  // 59: pad bus 6 PitchShifter slot 1, constant
    4.0f,  // 60: pad bus 6 PitchShifter slot 2, constant
    0.0f,  // 61: pad bus 6 PitchShifter slot 3, constant
    22000.0f,  // 62: FilterCutoff lane 6
    1.0f,  // 63: FilterResonance lane 6
    0.0f,  // 64: DistortionDrive lane 6
    0.0f,  // 65: pad bus 7 volume (dB), constant
    1.0f,  // 66: pad bus 7 pitch (ratio), constant
    1.0f,  // 67: pad bus 7 PitchShifter slot 0, constant
    256.0f,  // 68: pad bus 7 PitchShifter slot 1, constant
    4.0f,  // 69: pad bus 7 PitchShifter slot 2, constant
    0.0f,  // 70: pad bus 7 PitchShifter slot 3, constant
    22000.0f,  // 71: FilterCutoff lane 7
    1.0f,  // 72: FilterResonance lane 7
    0.0f,  // 73: DistortionDrive lane 7
    0.0f,  // 74: pad bus 8 volume (dB), constant
    1.0f,  // 75: pad bus 8 pitch (ratio), constant
    1.0f,  // 76: pad bus 8 PitchShifter slot 0, constant
    256.0f,  // 77: pad bus 8 PitchShifter slot 1, constant
    4.0f,  // 78: pad bus 8 PitchShifter slot 2, constant
    0.0f,  // 79: pad bus 8 PitchShifter slot 3, constant
    22000.0f,  // 80: FilterCutoff lane 8
    1.0f,  // 81: FilterResonance lane 8
    0.0f,  // 82: DistortionDrive lane 8
    2.0f,  // 83: MasterVolume
    1.0f,  // 84: MasterFineTune
    0.0f,  // 85: InputEqBass
    0.0f,  // 86: InputEqMid
    0.0f,  // 87: InputEqTreble
    0.0f,  // 88: LoFiWobble
    0.0f,  // 89: LoFiNoise
    1.0f,  // 90: LoFiTone
    0.0f,  // 91: output bus Distortion slot 0, constant
    500.0f,  // 92: DelayTime
    0.5f,  // 93: DelayFeedback
    0.0f,  // 94: output bus Echo slot 2, constant
    1.0f,  // 95: output bus Echo slot 3, constant
    0.0f,  // 96: DelayMix
    1.0f,  // 97: DelayTone
    0.0f,  // 98: DelayMode
    0.5f,  // 99: output bus Chorus slot 0, constant
    0.5f,  // 100: output bus Chorus slot 1, constant
    0.5f,  // 101: output bus Chorus slot 2, constant
    0.5f,  // 102: output bus Chorus slot 3, constant
    40.0f,  // 103: output bus Chorus slot 4, constant
    0.8f,  // 104: ChorusRate
    0.5f,  // 105: ChorusDepth
    0.0f,  // 106: ChorusMix
    1.0f,  // 107: MasterPitchShift
    256.0f,  // 108: output bus PitchShifter slot 1, constant
    4.0f,  // 109: output bus PitchShifter slot 2, constant
    0.0f,  // 110: output bus PitchShifter slot 3, constant
    0.0f,  // 111: ResonatorAmount
    4.0f,  // 112: ResonatorDecay
    0.0f,  // 113: ResonatorTune lane 0
    0.0f,  // 114: ResonatorTune lane 1
    0.0f,  // 115: ResonatorTune lane 2
    0.0f,  // 116: ResonatorTune lane 3
    0.0f,  // 117: ResonatorTune lane 4
    0.0f,  // 118: ResonatorTune lane 5
    0.0f,  // 119: ResonatorTune lane 6
    0.0f,  // 120: ResonatorTune lane 7
    0.0f,  // 121: ResonatorTune lane 8
    0.5f,  // 122: ReverbSize
    2.0f,  // 123: ReverbDecay
    20.0f,  // 124: ReverbPreDelay
    1.0f,  // 125: ReverbTone
    0.0f,  // 126: ReverbMix
    0.0f,  // 127: ReverbFreeze
    0.0f,  // 128: ShimmerAmount
    0.0f,  // 129: OutputEqBass
    0.0f,  // 130: OutputEqMid
    6.0f,  // 131: OutputEqTreble
    0.0f,  // 132: output bus Compressor slot 0, constant
    50.0f,  // 133: output bus Compressor slot 1, constant
    50.0f,  // 134: output bus Compressor slot 2, constant
    0.0f,  // 135: output bus Compressor slot 3, constant
    0.0f,  // 136: CompressorThreshold
    1.0f,  // 137: CompressorRatio
    0.01f,  // 138: CompressorAttack
    0.15f,  // 139: CompressorRelease
    0.0f,  // 140: CompressorMakeup
    10.0f,  // 141: output bus DuckVolume slot 5, constant
    0.0f,  // 142: CompressorSidechain
    0.0f,  // 143: FilterSwell
    0.0f,  // 144: LowCut
    2.0f,  // 145: Limiter
    0.0f,  // 146: Damping
    0.0f,  // 147: Choke
    1.0f,  // 148: PadBuses
    1.0f,  // 149: DampingCurve
};

// Kernel parameter of each engine parameter's lanes; parameter i owns entries kLaneStart[i] to kLaneStart[i + 1].
constexpr std::array<int32_t, 80> kLaneParameters = {
    92,  // DelayTime
    93,  // DelayFeedback
    96,  // DelayMix
    97,  // DelayTone
    98,  // DelayMode
    122,  // ReverbSize
    123,  // ReverbDecay
    124,  // ReverbPreDelay
    125,  // ReverbTone
    126,  // ReverbMix
    127,  // ReverbFreeze
    128,  // ShimmerAmount
    6, 17, 26, 35, 44, 53, 62, 71, 80,  // FilterCutoff
    7, 18, 27, 36, 45, 54, 63, 72, 81,  // FilterResonance
    143,  // FilterSwell
    8, 19, 28, 37, 46, 55, 64, 73, 82,  // DistortionDrive
    9,  // DistortionTone
    10,  // DistortionMix
    83,  // MasterVolume
    111,  // ResonatorAmount
    112,  // ResonatorDecay
    104,  // ChorusRate
    105,  // ChorusDepth
    106,  // ChorusMix
    88,  // LoFiWobble
    89,  // LoFiNoise
    90,  // LoFiTone
    85,  // InputEqBass
    86,  // InputEqMid
    87,  // InputEqTreble
    129,  // OutputEqBass
    130,  // OutputEqMid
    131,  // OutputEqTreble
    136,  // CompressorThreshold
    137,  // CompressorRatio
    140,  // CompressorMakeup
    142,  // CompressorSidechain
    138,  // CompressorAttack
    139,  // CompressorRelease
    144,  // LowCut
    145,  // Limiter
    146,  // Damping
    147,  // Choke
    113, 114, 115, 116, 117, 118, 119, 120, 121,  // ResonatorTune
    107,  // MasterPitchShift
    84,  // MasterFineTune
    148,  // PadBuses
    149,  // DampingCurve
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
    150,
    7,  // shared_lowpass_resonance
    143,  // swell
    88,  // wobble
    144,  // low_cut
    145,  // limiter
    146,  // damping
    147,  // choke
    148,  // pad_buses
    149,  // damping_curve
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
