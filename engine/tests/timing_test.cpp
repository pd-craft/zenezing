// Real-time ratios (render time / audio time) on the host. Timing under a sanitizer measures the sanitizer, so these
// tests skip there and run in the host-timing preset (optimised, no sanitizer). The phone's numbers come from a take.
#include <gtest/gtest.h>

#include <chrono>
#include <cstdio>
#include <string>
#include <vector>

#include "dsp/resonator.h"
#include "kernel_bus.h"
#include "master_chain.h"
#include "test_signals.h"

#if defined(__has_feature)
#if __has_feature(address_sanitizer) || __has_feature(thread_sanitizer) || __has_feature(realtime_sanitizer)
#define ZENEZING_TIMING_UNDER_SANITIZER 1
#endif
#endif

namespace zenezing {
namespace {

constexpr int32_t kRate = 48000;
constexpr int32_t kBlock = 128;
constexpr int32_t kSeconds = 10;
constexpr double kMaxChainRatio = .5;  // the full chain stays under half of real time
// A decaying tail costs at most this many times its first seconds. Host, Ryzen 5 3600, 2026-12-12: 1.00–1.02 with
// flush-to-zero, 1.67 without it.
constexpr double kMaxTailSlowdown = 1.3;

#ifdef ZENEZING_TIMING_UNDER_SANITIZER
#define ZENEZING_SKIP_UNDER_SANITIZER() GTEST_SKIP() << "timing under a sanitizer measures the sanitizer; run the host-timing preset"
#else
#define ZENEZING_SKIP_UNDER_SANITIZER() static_cast<void>(0)
#endif

using Clock = std::chrono::steady_clock;

double seconds_since(Clock::time_point start) { return std::chrono::duration<double>(Clock::now() - start).count(); }

void report(const std::string& name, double ratio) {
    std::printf("real-time ratio %-12s %.5f\n", name.c_str(), ratio);
    ::testing::Test::RecordProperty(name, std::to_string(ratio));
}

struct EffectCase {
    const char* name;
    EffectKind kind;
    std::vector<float> slots;
};

std::vector<float> resonator_slots() {
    std::vector<float> slots(kResonatorTuneSlot + kResonatorCount, 0.0f);
    slots[kResonatorAmountSlot] = .5f;
    slots[kResonatorDecaySlot] = 4.0f;
    for (int32_t r = 0; r < kResonatorCount; r++) slots[kResonatorTuneSlot + r] = 220.0f * (1.0f + .25f * r);
    return slots;
}

// Each effect on, alone, over 10 s of stereo noise (its per-sample path; none at its skip value).
TEST(Timing, RealTimeRatioPerEffect) {
    ZENEZING_SKIP_UNDER_SANITIZER();
    const std::vector<EffectCase> cases = {
        {"attenuation", EffectKind::Attenuation, {}},
        {"lowpass", EffectKind::Lowpass, {2000.0f, 1.0f}},
        {"distortion", EffectKind::Distortion, {.5f, .5f, 1.0f}},
        {"echo", EffectKind::Echo, {500.0f, .5f, 1.0f, .5f, .5f, .5f}},
        {"chorus", EffectKind::Chorus, {.8f, .5f, .5f}},
        {"resonator", EffectKind::Resonator, resonator_slots()},
        {"reverb", EffectKind::Reverb, {.5f, 2.0f, 20.0f, .5f, .5f, 0.0f, 0.0f}},
        {"shimmer", EffectKind::Reverb, {.5f, 2.0f, 20.0f, .5f, .5f, 0.0f, .5f}},
        {"lofi", EffectKind::LoFi, {0.0f, .3f, .6f}},
        {"eq", EffectKind::ThreeBandEq, {3.0f, -2.0f, 2.0f}},
        {"compressor", EffectKind::DuckVolume, {-20.0f, 4.0f, .01f, .1f, 3.0f, 10.0f, 0.0f}},
    };
    constexpr int32_t frames = kSeconds * test::KernelBus::kRate;
    std::vector<float> left = test::noise(frames, .5f, 1), right = test::noise(frames, .5f, 2);
    for (const EffectCase& c : cases) {
        test::KernelBus bus(c.kind, c.slots);
        if (c.kind == EffectKind::Attenuation) bus.set_volume(-6.0f);
        std::vector<float> l = left, r = right;
        Clock::time_point start = Clock::now();
        bus.process(l.data(), r.data(), 0, frames);
        report(c.name, seconds_since(start) / kSeconds);
    }
}

// The whole chain with every effect on, 16 held voices spread over the pads at different pitches, 10 s.
TEST(Timing, FullChainUnderHalfRealTime) {
    ZENEZING_SKIP_UNDER_SANITIZER();
    std::unique_ptr<MixerKernel> kernel = test::MasterChain::active().build(kRate, kBlock);
    // The highest voice reads its clip three times as fast: pitch 2 on the chain's Pitch Shifter at 1.5.
    std::vector<float> clip = test::noise(kRate * (3 * kSeconds + 1), .3f, 3);
    for (int32_t slot = 0; slot < 16; slot++) {
        VoiceStart voice;
        voice.clip = ClipView{clip.data(), static_cast<int32_t>(clip.size())};
        voice.channels = 1;
        voice.frequency = kRate;
        voice.bus = slot % chain::kPadCount;
        voice.pitch = .5f + .1f * slot;
        kernel->start(slot, voice);
    }
    std::vector<float> output(static_cast<size_t>(kBlock) * 2);
    Clock::time_point start = Clock::now();
    for (int32_t block = 0; block < kSeconds * kRate / kBlock; block++) kernel->render(output.data(), kBlock, 2);
    double ratio = seconds_since(start) / kSeconds;
    report("full-chain", ratio);
    EXPECT_EQ(16, kernel->active_voices()) << "a clip too short for its render";
    EXPECT_LT(ratio, kMaxChainRatio);
}

// A 30 s Echo and Reverb tail: the mean block time of its last 5 s (far below the smallest normal float) stays near
// that of seconds 1–3 (normal levels). Subnormal arithmetic would make the late blocks many times slower.
TEST(Timing, DecayingTailHasNoTimeSpike) {
    ZENEZING_SKIP_UNDER_SANITIZER();
    test::MasterChain chain = test::MasterChain::neutral();
    chain.set(chain::EngineParameter::DelayTime, 100.0f);
    chain.set(chain::EngineParameter::DelayFeedback, .5f);
    chain.set(chain::EngineParameter::DelayMix, 1.0f);
    chain.set(chain::EngineParameter::ReverbMix, 1.0f);
    std::unique_ptr<MixerKernel> kernel = chain.build(kRate, kBlock);
    std::vector<float> clip = test::noise(kRate / 10, .5f, 99);
    VoiceStart voice;
    voice.clip = ClipView{clip.data(), static_cast<int32_t>(clip.size())};
    voice.channels = 1;
    voice.frequency = kRate;
    kernel->start(0, voice);
    std::vector<float> output(static_cast<size_t>(kBlock) * 2);
    constexpr int32_t blocks_per_second = kRate / kBlock;
    double early = 0.0, late = 0.0;
    for (int32_t block = 0; block < 30 * blocks_per_second; block++) {
        Clock::time_point start = Clock::now();
        kernel->render(output.data(), kBlock, 2);
        double elapsed = seconds_since(start);
        if (block >= blocks_per_second && block < 3 * blocks_per_second) early += elapsed;
        if (block >= 25 * blocks_per_second) late += elapsed;
    }
    double early_mean = early / (2 * blocks_per_second), late_mean = late / (5 * blocks_per_second);
    report("tail-early", early_mean * kRate / kBlock);
    report("tail-late", late_mean * kRate / kBlock);
    EXPECT_LT(late_mean / early_mean, kMaxTailSlowdown);
}

}  // namespace
}  // namespace zenezing
