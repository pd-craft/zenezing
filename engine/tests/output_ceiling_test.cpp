#include <gtest/gtest.h>

#include <cmath>
#include <vector>

#include "dsp/output_stage.h"
#include "master_chain.h"
#include "test_signals.h"

namespace zenezing {
namespace {

constexpr int32_t kRate = 48000;
constexpr int32_t kBlock = 128;
constexpr int32_t kVoices = 64;
constexpr float kMinus1Db = .89125094f;
constexpr float kHardestHitGain = 1.4125375f;  // +3 dB, core/engine.cpp kMaxHitGain

// 64 voices of a full-scale clip, all in phase (the largest sum), through the default chain at each Limiter step:
// the output reaches the step's ceiling and stays at it (a float rounding of the gain's division allowed), Off at 0 dBFS.
TEST(OutputCeiling, SixtyFourFullLevelVoicesReachAndHoldEachCeiling) {
    std::vector<float> clip(kRate);
    for (int32_t n = 0; n < kRate; n++) clip[n] = static_cast<float>(std::sin(2.0 * test::kTestPi * 110.0 * n / kRate));
    struct Step {
        float depth_db, limit;
    };
    for (const Step step : {Step{0.0f, 1.0f}, Step{1.0f, .89125094f}, Step{3.0f, .70794578f}, Step{6.0f, .50118723f}}) {
        SCOPED_TRACE(testing::Message() << "depth " << step.depth_db << " dB");
        test::MasterChain chain = test::MasterChain::defaults();
        chain.set(chain::EngineParameter::Limiter, step.depth_db);
        std::unique_ptr<MixerKernel> kernel = chain.build(kRate, kBlock);
        for (int32_t slot = 0; slot < kVoices; slot++) {
            Voice voice;
            voice.clip = ClipView{clip.data(), static_cast<int32_t>(clip.size())};
            voice.channels = 1;
            voice.frequency = kRate;
            voice.bus = slot % chain::kPadCount;
            voice.token = slot + 1;
            voice.loop = true;
            kernel->start(slot, voice);
        }
        std::vector<float> output(static_cast<size_t>(kRate) * 2);
        kernel->render(output.data(), kRate, 2);
        float peak = test::peak(output, output, 0);
        EXPECT_GT(peak, step.limit * .999f) << "the voices drive the output stage";
        EXPECT_LE(peak, step.limit * (step.depth_db > 0.0f ? 1.000001f : 1.0f));
        EXPECT_EQ(0, test::non_finite(output, output));
    }
}

// One second of a steady sum of `pads` pads, each playing `clip`, with the Limiter and Low Cut off.
std::vector<float> steady_sum(const std::vector<float>& clip, int32_t pads) {
    std::unique_ptr<MixerKernel> kernel = test::MasterChain::neutral().build(kRate, kBlock);
    for (int32_t pad = 0; pad < pads; pad++) kernel->start(pad, test::looping_voice(clip, pad));
    std::vector<float> output;
    test::append_render(*kernel, kRate, output);
    return output;
}

// Limiter Off and Low Cut off: a sum with peaks just under 0 dBFS comes out bit for bit.
TEST(OutputCeiling, LimiterOffPassesUpToFullScaleBitForBit) {
    const std::vector<float> clip = test::sine_clip(110.0, .4999f);
    const std::vector<float> output = steady_sum(clip, 2);
    EXPECT_GT(test::peak(output, output, 0), .999f) << "just under 0 dBFS";
    for (int32_t n = kRate / 10; n < kRate; n++)  // past the notes' attack
        for (int32_t channel : {0, 1})
            ASSERT_EQ(clip[n] + clip[n], output[static_cast<size_t>(n) * 2 + channel]) << "frame " << n;
}

// Limiter Off, a sum up to +9.5 dBFS: the only thing that works on it is the cut at 0 dBFS, on every frame of the second.
// The sum itself is the same sound a quarter as loud, times 4: exact in float.
TEST(OutputCeiling, LimiterOffOnlyCutsALastingLoudSum) {
    const std::vector<float> loud = test::sine_clip(110.0, .75f);
    std::vector<float> quiet = loud;
    for (float& sample : quiet) sample /= 4.0f;
    const std::vector<float> sum = steady_sum(quiet, 4), output = steady_sum(loud, 4);
    ASSERT_EQ(sum.size(), output.size());
    EXPECT_NEAR(.75f, test::peak(sum, sum, 0), 1e-3f) << "the quarter stays under 0 dBFS";
    for (size_t i = 0; i < sum.size(); i++)
        ASSERT_EQ(std::fmin(1.0f, std::fmax(-1.0f, 4.0f * sum[i])), output[i]) << "frame " << i / 2;
}

// Limiter Off, one full-scale clip at the hardest hit: up to 0 dBFS the output is the clip times the hit's gain, bit for
// bit, and only what lies above is cut there.
TEST(OutputCeiling, LimiterOffPassesOneLoudHitUpToFullScale) {
    const std::vector<float> clip = test::sine_clip(110.0, 1.0f);
    std::unique_ptr<MixerKernel> kernel = test::MasterChain::neutral().build(kRate, kBlock);
    Voice voice = test::looping_voice(clip, 0);
    voice.gain = kHardestHitGain;
    kernel->start(0, voice);
    std::vector<float> output;
    test::append_render(*kernel, kRate, output);
    int32_t cut = 0, passed_above_minus_1_db = 0;
    for (int32_t n = kRate / 10; n < kRate; n++) {  // past the note's attack
        const float hit = clip[n] * kHardestHitGain;
        if (std::fabs(hit) > 1.0f) cut++;
        else if (std::fabs(hit) > kMinus1Db) passed_above_minus_1_db++;
        for (int32_t channel : {0, 1})
            ASSERT_EQ(std::fmin(1.0f, std::fmax(-1.0f, hit)), output[static_cast<size_t>(n) * 2 + channel]) << "frame " << n;
    }
    EXPECT_GT(cut, kRate / 10) << "the hit passes 0 dBFS";
    EXPECT_GT(passed_above_minus_1_db, kRate / 100) << "samples between -1 and 0 dBFS";
}

// A whole voice (attack, held sound, release) of a stereo clip, resampled and panned, at `gain`: what it adds to a bus.
std::vector<float> render_one_voice(const std::vector<float>& stereo, float gain) {
    Voice voice;
    voice.clip = ClipView{stereo.data(), static_cast<int32_t>(stereo.size())};
    voice.channels = 2;
    voice.frequency = kRate;
    voice.gain = gain;
    voice.pan = -.25f;
    voice.attack = attack_frames(false, kRate);
    voice.active = true;
    DiagnosticOnset onset;
    std::vector<float> bus(static_cast<size_t>(kRate) * 2);
    render_voice(voice, 1.3, kRate / 2, kRate, bus.data(), 0, onset);
    begin_release(voice, static_cast<float>(kRate) * kVoiceReleaseSeconds);
    render_voice(voice, 1.3, kRate / 2, kRate, bus.data() + kRate, 0, onset);
    EXPECT_FALSE(voice.active) << "the release ends the voice";
    return bus;
}

// Nothing in a voice works on its level: a voice is the same voice an eighth as loud, times 8 (exact in float), on every
// frame from attack to release, whether it stays under -1 dBFS or passes 0 dBFS.
TEST(OutputCeiling, AVoiceKeepsItsLevel) {
    const std::vector<float> clip = test::noise(kRate * 2, 1.0f, 11);
    for (const float gain : {.5f, .89f, 1.0f, kHardestHitGain}) {
        SCOPED_TRACE(testing::Message() << "gain " << gain);
        const std::vector<float> voice = render_one_voice(clip, gain), eighth = render_one_voice(clip, gain / 8.0f);
        EXPECT_NEAR(gain, test::peak(voice, voice, 0), .01f);
        for (size_t i = 0; i < voice.size(); i++) ASSERT_EQ(8.0f * eighth[i], voice[i]) << "frame " << i / 2;
    }
}

}  // namespace
}  // namespace zenezing
