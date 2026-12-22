// Which cores the audio thread may run on. A pure choice without platform headers, so the host tests build it; reading
// the phone's cores and asking the kernel stay in io/oboe/audio_output.cpp.
#pragma once

#include <array>
#include <cstdint>

namespace zenezing {

// Cores a set holds: bit N of a uint64_t is core N.
constexpr int32_t kMaxCores = 64;

constexpr bool has_core(uint64_t cores, int32_t core) noexcept {
    return ((cores >> static_cast<uint32_t>(core)) & 1u) != 0;
}

// Every core but cpu0, where phones handle most of their interrupts; 0 = leave the thread as the system set it: cpu0 is
// not allowed, its capacity is unknown, or too few other allowed cores have the same one. Not narrowed to `allowed`: the
// kernel does that itself, and a set taken while the app may use only a few cores could stay small after it may use
// more. `capacities[N]` is core N's relative speed, 0 when unknown.
uint64_t cores_without_cpu0(const std::array<int32_t, kMaxCores>& capacities, uint64_t allowed) noexcept;

}  // namespace zenezing
