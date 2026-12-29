// How an effect reads its parameters: by its own slot numbers, never by the chain's parameter ids.
#pragma once

#include <cstdint>

namespace zenezing {

// Valid for one block; every slot an effect names is present (MixerKernel::create refuses a shorter list).
struct SlotReader {
    const int32_t* slots;   // the parameter id of each slot
    const float* values;    // by parameter id: smoothed, constant within a block
    const float* targets;   // by parameter id: what the values smooth toward

    float value(int32_t slot) const noexcept [[clang::nonblocking]] { return values[slots[slot]]; }
    float target(int32_t slot) const noexcept [[clang::nonblocking]] { return targets[slots[slot]]; }
};

}  // namespace zenezing
