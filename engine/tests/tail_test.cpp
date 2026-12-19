#include <gtest/gtest.h>

#include <cmath>
#include <vector>

#include "master_chain.h"
#include "test_signals.h"

namespace zenezing {
namespace {

constexpr int32_t kRate = 48000;
constexpr int32_t kBlock = 128;
constexpr int32_t kTailSeconds = 30;

int32_t subnormals(const float* values, int32_t count) {
    int32_t found = 0;
    for (int32_t i = 0; i < count; i++)
        if (std::fpclassify(values[i]) == FP_SUBNORMAL) found++;
    return found;
}

// A short noise burst into Echo (100 ms, Feedback 0.5) and Reverb (Decay 2 s), then 30 s of decaying tail: by the end
// both tails have fallen far below the smallest normal float, so without flush-to-zero their memory would fill with
// subnormal values (the slow path). With it, none is left.
TEST(Tail, ThirtySecondEchoAndReverbTailsHoldNoSubnormals) {
    test::MasterChain chain = test::MasterChain::neutral();
    chain.set(chain::EngineParameter::DelayTime, 100.0f);
    chain.set(chain::EngineParameter::DelayFeedback, .5f);
    chain.set(chain::EngineParameter::DelayMix, 1.0f);
    chain.set(chain::EngineParameter::ReverbMix, 1.0f);
    std::unique_ptr<MixerKernel> kernel = chain.build(kRate, kBlock);
    std::vector<float> clip = test::noise(kRate / 10, .5f, 99);
    Voice voice;
    voice.clip = ClipView{clip.data(), static_cast<int32_t>(clip.size())};
    voice.channels = 1;
    voice.frequency = kRate;
    voice.token = 1;
    kernel->start(0, voice);
    std::vector<float> output(static_cast<size_t>(kBlock) * 2);
    float early = 0.0f, late = 0.0f;
    for (int32_t block = 0; block < kTailSeconds * kRate / kBlock; block++) {
        kernel->render(output.data(), kBlock, 2);
        float block_peak = test::peak(output, output, 0);
        if (block < kRate / kBlock) early = std::fmax(early, block_peak);
        late = block_peak;
        ASSERT_EQ(0, test::non_finite(output, output)) << "block " << block;
    }
    EXPECT_GT(early, .01f) << "the tails sounded";
    EXPECT_LT(late, 1e-30f) << "the tails decayed into the subnormal range";
    for (int32_t position : {4, 8}) {  // Echo, Reverb
        const EffectState& state = kernel->effect_state(test::master_effect(position));
        EXPECT_EQ(0, subnormals(state.memory, state.memory_floats)) << "effect " << position << " memory";
        EXPECT_EQ(0, subnormals(state.history.data(), kEffectHistoryFloats)) << "effect " << position << " history";
    }
}

}  // namespace
}  // namespace zenezing
