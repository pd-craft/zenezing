#include "io/audio_cores.h"

namespace zenezing {

namespace {

// Other allowed cores of cpu0's capacity that must remain, so the scheduler still has a choice among equal cores.
constexpr int32_t kMinPeersOfCpu0 = 2;

// Bits past the phone's last core included: the kernel ignores them.
constexpr uint64_t kAllButCpu0 = ~uint64_t{1};

}  // namespace

uint64_t cores_without_cpu0(const std::array<int32_t, kMaxCores>& capacities, uint64_t allowed) noexcept {
    if (!has_core(allowed, 0) || capacities[0] <= 0) return 0;
    int32_t peers = 0;
    for (int32_t core = 1; core < kMaxCores; core++)
        if (has_core(allowed, core) && capacities[core] == capacities[0]) peers++;
    return peers >= kMinPeersOfCpu0 ? kAllButCpu0 : 0;
}

}  // namespace zenezing
