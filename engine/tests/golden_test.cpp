#include <gtest/gtest.h>

#include <cmath>
#include <cstdint>
#include <vector>

#include "master_chain.h"
#include "test_signals.h"

namespace zenezing {
namespace {

constexpr int32_t kRate = 48000;
constexpr int32_t kBlock = 128;
// The stated tolerance: samples are hashed after rounding to this step (2^-16, about -96 dBFS), so a change below it
// (another compiler's multiply-add fusing) leaves the hash alone while any audible change moves it.
constexpr double kQuantum = 1.0 / 65536.0;
// The hash of the default chain's output for the fixed clips below; recorded from this test's own output on the host
// build (x86-64 clang, 2026-12-12). Re-record only for an intended change of the sound, and say so in the commit.
constexpr uint64_t kGoldenHash = 13588818516128928239ull;

// The fixed clips: a seeded noise burst and a decaying 330 Hz tone, each 0.5 s.
struct Clips {
    std::vector<float> noise = test::noise(kRate / 2, .5f, 2024);
    std::vector<float> tone = std::vector<float>(kRate / 2);
    Clips() {
        for (int32_t n = 0; n < kRate / 2; n++)
            tone[n] = .7f * static_cast<float>(std::exp(-4.0 * n / kRate) * std::sin(2.0 * test::kTestPi * 330.0 * n / kRate));
    }
};

// FNV-1a over the quantised samples of 1 s of the default chain playing the clips on two pads (one an octave down).
uint64_t render_hash(const Clips& clips) {
    std::unique_ptr<MixerKernel> kernel = test::MasterChain::defaults().build(kRate, kBlock);
    Voice voice;
    voice.channels = 1;
    voice.frequency = kRate;
    voice.clip = ClipView{clips.noise.data(), static_cast<int32_t>(clips.noise.size())};
    voice.bus = 2;
    voice.token = 1;
    kernel->start(0, voice);
    voice.clip = ClipView{clips.tone.data(), static_cast<int32_t>(clips.tone.size())};
    voice.bus = 6;
    voice.token = 2;
    voice.pitch = .5f;
    kernel->start(1, voice);
    std::vector<float> output(static_cast<size_t>(kRate) * 2);
    kernel->render(output.data(), kRate, 2);
    uint64_t hash = 1469598103934665603ull;
    for (float sample : output) {
        int64_t quantised = static_cast<int64_t>(std::llround(sample / kQuantum));
        for (int32_t byte = 0; byte < 8; byte++) {
            hash ^= static_cast<uint64_t>(quantised >> (byte * 8)) & 0xFFu;
            hash *= 1099511628211ull;
        }
    }
    return hash;
}

TEST(Golden, DefaultChainHashIsStable) {
    Clips clips;
    uint64_t hash = render_hash(clips);
    RecordProperty("hash", std::to_string(hash));
    EXPECT_EQ(kGoldenHash, hash) << "the default chain's output changed; hash now " << hash;
    EXPECT_EQ(hash, render_hash(clips)) << "a repeated run differs";
}

TEST(Golden, OneSampleChangeFailsTheHash) {
    Clips clips;
    uint64_t hash = render_hash(clips);
    clips.noise[1000] += .01f;
    EXPECT_NE(hash, render_hash(clips)) << "one input sample 0.01 larger";
}

}  // namespace
}  // namespace zenezing
