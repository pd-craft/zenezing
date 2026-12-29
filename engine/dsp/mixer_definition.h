// The chain the mixer kernel renders: buses, their effects and parameter slots, as plain data the chain definition
// fills. Read once by MixerKernel::create; nothing here is used while rendering.
#pragma once

#include <cstdint>

namespace zenezing {

enum class EffectKind : int32_t {
    Attenuation,
    Lowpass,
    Distortion,
    Echo,
    Chorus,
    PitchShifter,  // ratio only: folded into a voice's resampling step at its start
    DuckVolume,
    Reverb,
    Resonator,
    LoFi,
    ThreeBandEq,  // the last one: MixerKernel::create refuses a number above it
};

constexpr int32_t kNoParameter = -1;

struct EffectDefinition {
    EffectKind kind = EffectKind::Attenuation;
    // Parameter ids of the effect's slots, in the slot order each effect names; at least every slot the effect reads.
    const int32_t* parameters = nullptr;
    int32_t parameter_count = 0;
};

struct BusDefinition {
    int32_t parent = -1;  // -1 = none; else a later bus: the bus order is also the processing order
    int32_t volume_parameter = kNoParameter, pitch_parameter = kNoParameter;
    bool is_output = false;
    // A bus notes play on: its voices take the Swell attack, Damping and Choke, and a new note picks it by its index, so the
    // pad buses are the chain's first ones.
    bool pad = false;
    const EffectDefinition* effects = nullptr;
    int32_t effect_count = 0;
};

struct MixerDefinition {
    const BusDefinition* buses = nullptr;
    int32_t bus_count = 0;
    const float* initial_values = nullptr;  // one per parameter id
    int32_t parameter_count = 0;
    // Parameters the kernel reads by role, not through an effect slot; kNoParameter = absent.
    int32_t shared_lowpass_resonance = kNoParameter;  // a floor for every Lowpass's Q
    int32_t swell = kNoParameter;                     // pad voices' Swell attack (0 Manual, 1 Swell)
    int32_t wobble = kNoParameter;                    // Lo-Fi Wobble on every voice's step
    int32_t low_cut = kNoParameter;                   // output Low Cut (0 off, 1 on)
    int32_t limiter = kNoParameter;                   // output Limiter: its ceiling's depth below 0 dBFS (dB, 0 = Off)
    int32_t damping = kNoParameter;                   // pad voices' Damping time (s)
    int32_t choke = kNoParameter;                     // pad voices' Choke time (ms)
    int32_t pad_buses = kNoParameter;                 // pad buses new voices go to (a count; absent = every one)
    int32_t damping_curve = kNoParameter;             // pad voices' Damping curve (a kDampingHoldShares choice)
};

}  // namespace zenezing
