// Resonator: nine tuned two-pole band-passes driven by the bus's mono sum; their sum is added to both sides.
#pragma once

#include "dsp/dsp_math.h"
#include "dsp/effect_state.h"

namespace zenezing {

constexpr int32_t kResonatorCount = 9;
constexpr float kResonatorOutputGain = 1.0f;  // the sum at Amount 1, before the wet headroom: a note at a resonator's pitch rings it to about its own level
constexpr float kResonatorMinHz = 20.0f;      // a tuning below (0 = no note for that pad) leaves that resonator off

// Parameter slots: 0 Amount, 1 Decay (s), 2 … 2 + kResonatorCount − 1 the tunings (Hz).
constexpr int32_t kResonatorAmountSlot = 0, kResonatorDecaySlot = 1, kResonatorTuneSlot = 2;
// History: 2r, 2r + 1 = y[n−1], y[n−2] of resonator r; then the input's x[n−1], x[n−2].
constexpr int32_t kResonatorInputHistory = 2 * kResonatorCount;

// One resonator's (a1, a2, gain) for y = gain·(x − x[n−2]) + a1·y[n−1] − a2·y[n−2]: a constant-peak-gain band-pass at
// `hz` (gain ≈ 1 at its pitch) whose ring falls by 60 dB in `decay_seconds`; all 0 (off) below kResonatorMinHz or
// above 0.45 × the rate.
Float3 resonator_coefficients(float hz, float decay_seconds, int32_t sample_rate) noexcept [[clang::nonblocking]];

// The whole block: the resonators run one at a time over it (states in locals); their sum × Amount × wet headroom ×
// kResonatorOutputGain is added to both sides of `bus` (interleaved stereo), the dry signal passes undelayed.
// state.memory: [0, capacity) the mono input, [capacity, 2 × capacity) the resonators' sum. A resonator without a
// tuning is silent and its ring cleared, so a retune starts clean. `tunes` holds kResonatorCount values.
void resonate(EffectState& state, float* bus, int32_t frames, int32_t capacity, float amount, float decay_seconds,
              const float* tunes, int32_t sample_rate) noexcept [[clang::nonblocking]];

}  // namespace zenezing
