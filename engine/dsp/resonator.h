// Resonator: nine tuned two-pole band-passes driven by the bus's mono sum; their sum is added to both sides.
#pragma once

#include "dsp/dsp_math.h"
#include "dsp/effect_state.h"
#include "dsp/moving_gain.h"
#include "dsp/slot_reader.h"

namespace zenezing {

constexpr int32_t kResonatorCount = 9;
constexpr float kResonatorOutputGain = 1.0f;  // the sum at Amount 1, before the wet headroom: a note at a resonator's pitch rings it to about its own level
constexpr float kResonatorMinHz = 20.0f;      // a tuning below (0 = no note for that pad) leaves that resonator off
// Frames in which a string that loses its note fades to silence: one block of a 96-frame burst, whatever the block size.
constexpr int32_t kResonatorFadeFrames = 96;

// Parameter slots: 0 Amount, 1 Decay (s), 2 … 2 + kResonatorCount − 1 the tunings (Hz).
constexpr int32_t kResonatorAmountSlot = 0, kResonatorDecaySlot = 1, kResonatorTuneSlot = 2;
// History: 2r, 2r + 1 = y[n−1], y[n−2] of resonator r; then the input's x[n−1], x[n−2]; each string's tuning (Hz) in the
// last block, 0 = silent; the frames left of its fade, 0 = none; the Amount the last block ended with.
constexpr int32_t kResonatorInputHistory = 2 * kResonatorCount;
constexpr int32_t kResonatorTuningHistory = kResonatorInputHistory + 2;
constexpr int32_t kResonatorFadeHistory = kResonatorTuningHistory + kResonatorCount;
constexpr int32_t kResonatorAmountHistory = kResonatorFadeHistory + kResonatorCount;
static_assert(kResonatorAmountHistory < kGainsHeldHistory);

// True for a tuning a resonator rings at: from kResonatorMinHz to 0.45 × the rate.
inline bool resonator_tuned(float hz, int32_t sample_rate) noexcept [[clang::nonblocking]] {
    return hz >= kResonatorMinHz && hz <= static_cast<float>(sample_rate) * .45f;
}

// One resonator's (a1, a2, gain) for y = gain·(x − x[n−2]) + a1·y[n−1] − a2·y[n−2]: a constant-peak-gain band-pass at
// `hz` (gain ≈ 1 at its pitch) whose ring falls by 60 dB in `decay_seconds`; all 0 (off) when not
// resonator_tuned.
Float3 resonator_coefficients(float hz, float decay_seconds, int32_t sample_rate) noexcept [[clang::nonblocking]];

// The whole block: the resonators run one at a time over it (states in locals); their sum × Amount × wet headroom ×
// kResonatorOutputGain is added to both sides of `bus` (interleaved stereo), the dry signal passes undelayed.
// state.memory: [0, capacity) the mono input, [capacity, 2 × capacity) the resonators' sum. `tunes` holds
// kResonatorCount values. `amount` (0–1) is the value before the first frame, `amount_step` its change per frame (0 at
// rest). A resonator that loses its tuning keeps the last one while its output fades out over
// kResonatorFadeFrames, then its ring is cleared: silent, and the next tuning starts clean.
void resonate(EffectState& state, float* bus, int32_t frames, int32_t capacity, float amount, float decay_seconds,
              const float* tunes, int32_t sample_rate, float amount_step = 0.0f) noexcept [[clang::nonblocking]];

// What the kernel calls for EffectKind::Resonator.
struct Resonator {
    static constexpr int32_t kSlotCount = kResonatorTuneSlot + kResonatorCount;
    static int32_t memory_floats(int32_t sample_rate, int32_t capacity) noexcept;
    // Amount 0, and no ramp down to it left to play.
    static bool off(const SlotReader& slots, const EffectState& state) noexcept [[clang::nonblocking]];
    // A block while it is off: the rings end, so no stale halo sounds when Amount returns; the last gain goes with them, so
    // it returns at its own gain, into silent strings.
    static void skip(EffectState& state, const float* bus, int32_t frames) noexcept [[clang::nonblocking]];
    static void run(const SlotReader& slots, EffectState& state, float* bus, int32_t frames, int32_t capacity,
                    int32_t sample_rate) noexcept [[clang::nonblocking]];
};

}  // namespace zenezing
