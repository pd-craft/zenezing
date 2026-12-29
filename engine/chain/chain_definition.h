// The engine parameter table and the instrument's chain, kept by hand. Kotlin twin, changed in the same commit:
// shared/src/commonMain/kotlin/com/pdcraft/zenezing/domain/catalogue/EngineTable.kt (same ids, lanes, start values and
// fingerprint; each side's fingerprint test rejects a one-sided edit).
#pragma once

#include <cstdint>

#include "dsp/mixer_definition.h"

namespace zenezing::chain {

// Engine parameter ids: the id of setParam(id, lane, value), in engine units. A pad parameter has one lane per pad.
enum class EngineParameter : int32_t {
    DelayTime = 0,  // ms
    DelayFeedback = 1,  // fraction
    DelayMix = 2,  // fraction
    DelayTone = 3,  // fraction
    DelayMode = 4,  // choice 0 tape, 1 ping-pong
    ReverbSize = 5,  // fraction
    ReverbDecay = 6,  // s
    ReverbPreDelay = 7,  // ms
    ReverbTone = 8,  // fraction
    ReverbMix = 9,  // fraction
    ReverbFreeze = 10,  // choice 0 off, 1 on
    ShimmerAmount = 11,  // fraction
    FilterCutoff = 12,  // Hz, 9 lanes
    FilterResonance = 13,  // Q, 9 lanes
    FilterSwell = 14,  // choice 0 manual, 1 swell
    DistortionDrive = 15,  // fraction, 9 lanes
    DistortionTone = 16,  // fraction
    DistortionMix = 17,  // fraction
    MasterVolume = 18,  // dB
    ResonatorAmount = 19,  // fraction
    ResonatorDecay = 20,  // s
    ChorusRate = 21,  // Hz
    ChorusDepth = 22,  // fraction
    ChorusMix = 23,  // fraction
    LoFiWobble = 24,  // fraction
    LoFiNoise = 25,  // fraction
    LoFiTone = 26,  // fraction
    InputEqBass = 27,  // dB
    InputEqMid = 28,  // dB
    InputEqTreble = 29,  // dB
    OutputEqBass = 30,  // dB
    OutputEqMid = 31,  // dB
    OutputEqTreble = 32,  // dB
    CompressorThreshold = 33,  // dB
    CompressorRatio = 34,  // ratio
    CompressorMakeup = 35,  // dB
    CompressorSidechain = 36,  // fraction
    CompressorAttack = 37,  // s
    CompressorRelease = 38,  // s
    LowCut = 39,  // choice 0 off, 1 on
    Limiter = 40,  // dB the ceiling lies below 0 dBFS, 0 = off
    Damping = 41,  // s, 0 = off
    Choke = 42,  // ms, 0 = off
    ResonatorTune = 43,  // Hz, 0 = that resonator off, 9 lanes
    MasterPitchShift = 44,  // ratio, latched per note
    MasterFineTune = 45,  // ratio, live smoothed
    PadBuses = 46,  // count 1, 4 or 9: the pad buses new notes go to
    DampingCurve = 47,  // choice 0 fade, 1 hold a third, 2 hold two thirds (kDampingHoldShares), latched per note
};
constexpr int32_t kEngineParameterCount = 48;
// Pad buses are buses 0 to kPadCount - 1: pad k plays on bus k modulo the PadBuses count; bus k is lane k of a pad
// parameter.
constexpr int32_t kPadCount = 9;
constexpr int32_t kOutputBus = 9;
// FNV-1a 64: the parameter count, then per id its Kotlin name, a 0 byte, its lane count and its start value bits
// (chain_definition_test.cpp FingerprintMatchesTheTable).
constexpr uint64_t kTableFingerprint = 0xe795af78a22289f6ull;

// The chain: buses (children first), effects, kernel parameter slots, start values and role ids. Not real-time.
const MixerDefinition& definition() noexcept;
// Lanes of an engine parameter; 0 for an id out of range.
int32_t lane_count(int32_t id) noexcept [[clang::nonblocking]];
// The kernel parameter of an engine parameter's lane; kNoParameter for an id or lane out of range.
int32_t kernel_parameter(int32_t id, int32_t lane) noexcept [[clang::nonblocking]];

}  // namespace zenezing::chain
