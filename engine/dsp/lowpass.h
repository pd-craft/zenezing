// Lowpass: the pads' resonant low-pass filter.
#pragma once

#include "dsp/biquad.h"
#include "dsp/effect_state.h"
#include "dsp/slot_reader.h"

namespace zenezing {

constexpr float kLowpassOffHz = 20000.0f;  // a Lowpass at or above this is off

// Parameter slots: cutoff (Hz), Q. History: the biquad's two states, per channel.
constexpr int32_t kLowpassCutoffSlot = 0, kLowpassQSlot = 1;

// What the kernel calls for EffectKind::Lowpass.
struct Lowpass {
    static constexpr int32_t kSlotCount = kLowpassQSlot + 1;
    // Cutoff at or above kLowpassOffHz.
    static bool off(const SlotReader& slots, const EffectState& state) noexcept [[clang::nonblocking]];
    static void skip(EffectState& state, const float* bus, int32_t frames) noexcept [[clang::nonblocking]];
    static void settle(EffectState& state) noexcept [[clang::nonblocking]];
    // The first block after a skip, before its frames; `filter` is that block's.
    static void prime(EffectState& state, const float* bus, const Biquad& filter) noexcept [[clang::nonblocking]];
    // `min_q`: the floor every Lowpass shares; the slot's Q counts above it.
    static void run(const SlotReader& slots, EffectState& state, float* bus, int32_t frames, int32_t capacity,
                    int32_t sample_rate, float min_q) noexcept [[clang::nonblocking]];
};

}  // namespace zenezing
