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

// The soft clip as a function of its definition, in double: unity up to −6 dBFS, then x / (1 + x) shaped to slope 1 at
// the knee and bounded below 1.
double reference_soft_clip(double x) {
    const double knee = std::pow(10.0, -6.0 / 20.0);
    double magnitude = std::fabs(x);
    if (magnitude <= knee) return x;
    double over = (magnitude - knee) / (1.0 - knee);
    return (x < 0.0 ? -1.0 : 1.0) * (knee + (1.0 - knee) * over / (1.0 + over));
}

// 64 voices of a full-scale clip, all in phase (the largest sum), through the default chain at each Limiter choice:
// the output never exceeds −1 dBFS (a float rounding of the safety limiter's division allowed).
TEST(OutputCeiling, SixtyFourFullLevelVoicesStayAtOrBelowMinus1Dbfs) {
    std::vector<float> clip(kRate);
    for (int32_t n = 0; n < kRate; n++) clip[n] = static_cast<float>(std::sin(2.0 * test::kTestPi * 110.0 * n / kRate));
    for (float choice : {0.0f, 1.0f, 2.0f}) {
        test::MasterChain chain = test::MasterChain::defaults();
        chain.set(chain::EngineParameter::Limiter, choice);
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
        // The voices drive the output stage to its limit: the riding ceiling through the soft clip (−3 dB sits above the
        // knee, so it saturates), or for Off the safety limiter.
        float limit = choice > 0.0f ? soft_clip(db_to_gain(-kLimiterStepDb * choice)) : kSafetyCeiling;
        EXPECT_GT(peak, limit * .99f) << "choice " << choice << ": the voices drive the output stage";
        EXPECT_LE(peak, kSafetyCeiling * 1.000001f) << "choice " << choice;
        EXPECT_EQ(0, test::non_finite(output, output)) << "choice " << choice;
    }
}

TEST(OutputCeiling, SoftClipMatchesItsReferenceFunction) {
    EXPECT_NEAR(std::pow(10.0, -6.0 / 20.0), kSoftClipKnee, 1e-7) << "knee at -6 dBFS";
    std::vector<float> grid;
    for (int32_t i = -8000; i <= 8000; i++) grid.push_back(i * .001f);
    for (float x : {1e3f, -1e3f, 1e6f, -1e6f}) grid.push_back(x);
    std::vector<float> staged = grid;
    soft_clip_stage(staged.data(), static_cast<int32_t>(staged.size()), 1);
    for (size_t i = 0; i < grid.size(); i++) {
        EXPECT_NEAR(reference_soft_clip(grid[i]), soft_clip(grid[i]), 1e-6) << "x=" << grid[i];
        EXPECT_EQ(soft_clip(grid[i]), staged[i]) << "the stage applies the same curve, x=" << grid[i];
    }
}

}  // namespace
}  // namespace zenezing
