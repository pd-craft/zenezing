#include <gtest/gtest.h>

#include <algorithm>
#include <array>
#include <cstdint>
#include <initializer_list>

#include "io/audio_cores.h"

namespace zenezing {
namespace {

constexpr uint64_t kLeaveAsIs = 0;
constexpr uint64_t kAllButCpu0 = 0xFFFF'FFFF'FFFF'FFFE;

std::array<int32_t, kMaxCores> capacities(std::initializer_list<int32_t> cores) {
    std::array<int32_t, kMaxCores> all{};
    std::copy(cores.begin(), cores.end(), all.begin());
    return all;
}

// Pixel 7: 4 small, 2 middle, 2 big cores.
TEST(AudioCores, Pixel7LeavesOutOnlyCpu0) {
    EXPECT_EQ(cores_without_cpu0(capacities({160, 160, 160, 160, 498, 498, 1024, 1024}), 0xFF), kAllButCpu0);
}

TEST(AudioCores, SixSmallAndTwoBigLeavesOutOnlyCpu0) {
    EXPECT_EQ(cores_without_cpu0(capacities({380, 380, 380, 380, 380, 380, 1024, 1024}), 0xFF), kAllButCpu0);
}

TEST(AudioCores, AllEqualLeavesOutOnlyCpu0) {
    EXPECT_EQ(cores_without_cpu0(capacities({1024, 1024, 1024, 1024, 1024, 1024, 1024, 1024}), 0xFF), kAllButCpu0);
}

TEST(AudioCores, TwoPeersAreEnoughOneIsNot) {
    EXPECT_EQ(cores_without_cpu0(capacities({300, 300, 300, 1024}), 0b1111), kAllButCpu0);
    EXPECT_EQ(cores_without_cpu0(capacities({300, 300, 800, 1024}), 0b1111), kLeaveAsIs);
}

TEST(AudioCores, APeerThatIsNotAllowedDoesNotCount) {
    EXPECT_EQ(cores_without_cpu0(capacities({300, 300, 300, 1024}), 0b1011), kLeaveAsIs);
}

// Opened while only the small cores are allowed: the thread may use the others once the app may.
TEST(AudioCores, ASmallAllowedSetDoesNotNarrowTheCoresAskedFor) {
    EXPECT_EQ(cores_without_cpu0(capacities({160, 160, 160, 160, 498, 498, 1024, 1024}), 0x0F), kAllButCpu0);
}

TEST(AudioCores, UnreadableCapacitiesLeaveTheThreadAsItIs) {
    EXPECT_EQ(cores_without_cpu0(capacities({}), 0xFF), kLeaveAsIs);
    EXPECT_EQ(cores_without_cpu0(capacities({0, 160, 160, 160, 498, 498, 1024, 1024}), 0xFF), kLeaveAsIs);
}

TEST(AudioCores, Cpu0NotAllowedLeavesTheThreadAsItIs) {
    EXPECT_EQ(cores_without_cpu0(capacities({160, 160, 160, 160, 498, 498, 1024, 1024}), 0xFE), kLeaveAsIs);
}

TEST(AudioCores, PeersCountUpToTheLastCore) {
    std::array<int32_t, kMaxCores> equal{};
    equal.fill(1024);
    EXPECT_EQ(cores_without_cpu0(equal, UINT64_MAX), kAllButCpu0);
    // The two peers are the last two cores.
    std::array<int32_t, kMaxCores> peers_last{};
    peers_last[0] = peers_last[62] = peers_last[63] = 200;
    EXPECT_EQ(cores_without_cpu0(peers_last, UINT64_MAX), kAllButCpu0);
}

}  // namespace
}  // namespace zenezing
