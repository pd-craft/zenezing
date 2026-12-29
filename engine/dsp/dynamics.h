// The gain computer of DuckVolume (the Compressor card): peak detection with attack and release, a soft knee, ratio and make-up.
#pragma once

#include "dsp/dsp_math.h"
#include "dsp/effect_state.h"
#include "dsp/slot_reader.h"

namespace zenezing {

// Parameter slots of a DuckVolume entry: threshold (dB), ratio, attack and release (s), make-up (dB), knee (dB), sidechain mix.
constexpr int32_t kDynamicsThresholdSlot = 0, kDynamicsRatioSlot = 1, kDynamicsAttackSlot = 2, kDynamicsReleaseSlot = 3,
                  kDynamicsMakeupSlot = 4, kDynamicsKneeSlot = 5, kDynamicsSidechainSlot = 6;

struct DynamicsSetup {
    float threshold, ratio, attack_coefficient, release_coefficient, detection, knee, makeup;  // dB, ratio, one-pole coefficients, detection gain, dB, dB
};

// Per-block values; times in ms, `detection` = the input's weight in the detector (an external sidechain is silent).
DynamicsSetup dynamics_setup(float threshold_db, float ratio, float attack_ms, float release_ms, float detection,
                             float knee_db, float makeup_db, int32_t sample_rate) noexcept [[clang::nonblocking]];

// At rest (no make-up, and ratio 1 or the envelope below the knee for the whole block) the gain is exactly 1, so only
// the envelope needs to run: true after it ran it over the block (the bus is left untouched). The one-pole envelope
// never exceeds the larger of its start value and the block's detected peak, which makes the check exact.
bool dynamics_rest_block(EffectState& state, const DynamicsSetup& setup, const float* bus, int32_t frames) noexcept
    [[clang::nonblocking]];

// One stereo frame: the envelope always runs; the gain applies only to a non-silent frame.
void dynamics_frame(EffectState& state, const DynamicsSetup& setup, float left, float right, float& out_left,
                    float& out_right) noexcept [[clang::nonblocking]];

// What the kernel calls for EffectKind::DuckVolume.
struct DuckVolume {
    static constexpr int32_t kSlotCount = kDynamicsSidechainSlot + 1;
    // At rest (dynamics_rest_block) the bus passes untouched.
    static void run(const SlotReader& slots, EffectState& state, float* bus, int32_t frames, int32_t capacity,
                    int32_t sample_rate) noexcept [[clang::nonblocking]];
};

}  // namespace zenezing
