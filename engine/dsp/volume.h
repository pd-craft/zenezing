// The volume stage of a bus (Attenuation): its gain, moving linearly across a block when the volume changes.
#pragma once

#include "dsp/dsp_math.h"
#include "dsp/effect_state.h"
#include "dsp/slot_reader.h"

namespace zenezing {

// Parameter slot: the volume of the bus (dB), which MixerKernel::create puts there; a chain gives the effect no slot.
constexpr int32_t kVolumeSlot = 0;
// History: the gain the last block ended with.
constexpr int32_t kVolumeGainHistory = 0;

// What the kernel calls for EffectKind::Attenuation.
struct Attenuation {
    static constexpr int32_t kSlotCount = 0;  // of a chain's list
    // Volume 0 dB, and no ramp from another gain left to play.
    static bool off(const SlotReader& slots, const EffectState& state) noexcept [[clang::nonblocking]];
    static void skip(EffectState& state, const float* bus, int32_t frames) noexcept [[clang::nonblocking]];
    // The volume at rest, or moving linearly across the block, so a change makes no step at a block edge.
    static void run(const SlotReader& slots, EffectState& state, float* bus, int32_t frames, int32_t capacity,
                    int32_t sample_rate) noexcept [[clang::nonblocking]];
};

}  // namespace zenezing
