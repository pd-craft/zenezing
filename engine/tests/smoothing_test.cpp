#include <gtest/gtest.h>

#include <vector>

#include "master_chain.h"

namespace zenezing {
namespace {

constexpr int32_t kRate = 48000;
constexpr int32_t kMaxBlocks = 2000;  // 4 s at 96 frames: far beyond the 5 ms smoothing

// Blocks of `block` frames until the parameter equals its target; -1 if it never does within kMaxBlocks.
int32_t blocks_to_target(MixerKernel& kernel, int32_t id, int32_t block) {
    std::vector<float> output(static_cast<size_t>(block) * 2);
    for (int32_t i = 1; i <= kMaxBlocks; i++) {
        kernel.render(output.data(), block, 2);
        if (kernel.parameter(id) == kernel.target(id)) return i;
    }
    return -1;
}

// A smoothed parameter reaches its target exactly (the snap after the last rounding step), so the neutral rules that
// compare with 0 fire again: at the 96- and 128-frame blocks where a plain exponential step stalls one float short.
TEST(Smoothing, ReachesTargetExactlyAt96And128FrameBlocks) {
    struct Step {
        int32_t id;
        float from, to;
    };
    using chain::EngineParameter;
    const int32_t volume = test::kernel_id(EngineParameter::MasterVolume);
    const Step steps[] = {{volume, -40.0f, 0.0f},
                          {volume, 2.0f, 0.0f},
                          {test::kernel_id(EngineParameter::DelayMix), 1.0f, 0.0f},
                          {test::kernel_id(EngineParameter::ReverbMix), .37f, 0.0f},
                          {test::kernel_id(EngineParameter::FilterCutoff), 1000.0f, 22000.0f},
                          {test::kernel_id(EngineParameter::Limiter), 2.0f, 0.0f},
                          {test::kernel_id(EngineParameter::LowCut), 0.0f, 1.0f}};
    for (int32_t block : {96, 128}) {
        for (const Step& step : steps) {
            std::unique_ptr<MixerKernel> kernel = test::MasterChain::neutral().build(kRate, block);
            kernel->set_parameter_now(step.id, step.from);
            kernel->set_target(step.id, step.to);
            int32_t blocks = blocks_to_target(*kernel, step.id, block);
            EXPECT_GT(blocks, 0) << "block " << block << " id " << step.id << ": stalled at " << kernel->parameter(step.id);
            EXPECT_EQ(step.to, kernel->parameter(step.id)) << "block " << block << " id " << step.id;
            // It stays there.
            std::vector<float> output(static_cast<size_t>(block) * 2);
            kernel->render(output.data(), block, 2);
            EXPECT_EQ(step.to, kernel->parameter(step.id)) << "block " << block << " id " << step.id << " after one more block";
        }
    }
}

}  // namespace
}  // namespace zenezing
