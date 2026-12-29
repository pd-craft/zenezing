// Pitch shifter: a ratio only. It acts by resampling, on the step of a voice from its start, so it has no block to run.
#pragma once

#include <cmath>
#include <cstdint>

#include "dsp/dsp_math.h"
#include "dsp/slot_reader.h"

namespace zenezing {

constexpr float kMinShifterRatio = .25f, kMaxShifterRatio = 4.0f;
constexpr float kShifterNeutralTolerance = 1e-5f;  // a ratio this close to 1 counts as 1: the step stays bit for bit

// Parameter slot: the ratio.
constexpr int32_t kShifterRatioSlot = 0;

// What the kernel calls for EffectKind::PitchShifter.
struct PitchShifter {
    static constexpr int32_t kSlotCount = kShifterRatioSlot + 1;
    // The factor on a new voice's step, exactly 1 when neutral. Read from the target: the newest key, not the smoothed one.
    static float ratio(const SlotReader& slots) noexcept [[clang::nonblocking]] {
        const float value = clamp_f(slots.target(kShifterRatioSlot), kMinShifterRatio, kMaxShifterRatio);
        return std::fabs(value - 1.0f) > kShifterNeutralTolerance ? value : 1.0f;
    }
};

}  // namespace zenezing
