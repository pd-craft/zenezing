// The per-effect state the kernel keeps between blocks; every field is audio thread only once rendering starts.
#pragma once

#include <array>
#include <cstdint>

namespace zenezing {

constexpr int32_t kEffectHistoryFloats = 64;

// EffectState::cleared of a filter settled at rest by a silent pad bus (below 0: never a count, never primed).
constexpr int32_t kSettledAtRest = -1;

struct EffectState {
    // The effect's ring (delay line, reverb tank, resonator scratch); sized and zeroed by MixerKernel::configure.
    float* memory = nullptr;
    int32_t memory_floats = 0;
    // Filter states and small per-effect values; each effect names its slots.
    std::array<float, kEffectHistoryFloats> history{};
    int32_t write = 0;
    double phase = 0.0;  // running time (s)
    float envelope = 0.0f;
    // Above 0 after the effect was off: a filter is primed on return, a reverb counts its zeroed memory floats;
    // kSettledAtRest after a silent pad bus's skip: the filter resumes from its zeroed history, unprimed.
    int32_t cleared = 0;
    // Echo's read delay in frames while it glides to the Time target (double: sub-frame steps on a 5 s line); 0 = snap.
    double delay = 0.0;
    // Echo's Time crossfade: the old read tap's delay in frames and its remaining weight (1 → 0; 0 = no crossfade).
    double fade_delay = 0.0;
    float fade = 0.0f;
    // Lo-Fi's noise generator (xorshift32; configure seeds it non-zero).
    uint32_t noise = 0;
};

}  // namespace zenezing
