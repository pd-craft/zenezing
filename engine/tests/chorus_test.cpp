#include <gtest/gtest.h>

#include <cmath>
#include <functional>
#include <vector>

#include "dsp/chorus.h"
#include "test_signals.h"

namespace zenezing {
namespace {

constexpr int32_t kRate = 48000;
constexpr int32_t kBlock = 256;
constexpr int32_t kLineFrames = static_cast<int32_t>(kChorusLineSeconds * kRate);  // the kernel's Chorus line

// One second of a 220 Hz sine (both sides) through the Chorus as the kernel runs it: a setup per block, the LFO
// advancing in cycles.
void render(float mix, float depth, float rate, const std::function<void(float, float, float)>& frame) {
    std::vector<float> memory(static_cast<size_t>(kLineFrames) * 2);
    EffectState state;
    state.memory = memory.data();
    state.memory_floats = kLineFrames * 2;
    float phase = 0.0f;
    for (int32_t start = 0; start < kRate; start += kBlock) {
        ChorusSetup setup = chorus_coefficients(mix, rate, depth, phase, kBlock, kRate);
        phase = frac_f(phase + rate * kBlock / kRate);
        for (int32_t n = start; n < start + kBlock; n++) {
            float x = .9f * static_cast<float>(std::sin(2.0 * test::kTestPi * 220.0 * n / kRate));
            float left, right;
            chorus_frame(state, setup, x, x, left, right);
            state.write = (state.write + 1) % kLineFrames;
            frame(x, left, right);
        }
    }
}

void expect_all_ge(Float3 v, float bound, const char* label, float depth, float phase) {
    EXPECT_TRUE(v.x >= bound && v.y >= bound && v.z >= bound) << label << " depth=" << depth << " phase=" << phase;
}

void expect_all_le(Float3 v, float bound, const char* label, float depth, float phase) {
    EXPECT_TRUE(v.x <= bound && v.y <= bound && v.z <= bound) << label << " depth=" << depth << " phase=" << phase;
}

void expect_continuous(Float3 delay, Float3 step, Float3 next, float rate, float phase) {
    EXPECT_LT(std::fabs(delay.x + kBlock * step.x - next.x), 1e-2f) << "rate=" << rate << " phase=" << phase;
    EXPECT_LT(std::fabs(delay.y + kBlock * step.y - next.y), 1e-2f) << "rate=" << rate << " phase=" << phase;
    EXPECT_LT(std::fabs(delay.z + kBlock * step.z - next.z), 1e-2f) << "rate=" << rate << " phase=" << phase;
}

// The skip sits at Mix 0: there the Chorus returns its input exactly, at any Depth and Rate.
TEST(Chorus, ZeroMixIsDry) {
    for (float depth : {0.0f, .5f, 1.0f}) {
        double dry_error = 0.0, wet_change = 0.0, wet_peak = 0.0;
        render(0.0f, depth, 5.0f, [&](float x, float left, float right) {
            dry_error = std::fmax(dry_error, std::fmax(std::fabs(left - x), std::fabs(right - x)));
        });
        render(1.0f, depth, 5.0f, [&](float x, float left, float right) {
            wet_change = std::fmax(wet_change, std::fabs(left - x));
            wet_peak = std::fmax(wet_peak, std::fmax(std::fabs(left), std::fabs(right)));
        });
        EXPECT_EQ(0.0, dry_error) << "depth=" << depth;
        // Can fail: at Mix 1 the swaying copies change the signal, and the crossfade keeps the level.
        EXPECT_GT(wet_change, .05) << "depth=" << depth;
        EXPECT_LT(wet_peak, 1.01) << "depth=" << depth;
    }
}

TEST(Chorus, CoefficientsTapsInsideTheirSweepAndContinuous) {
    const float ms_to_frames = kRate / 1000.0f;
    for (float depth : {0.0f, .5f, 1.0f}) {
        for (float rate : {.1f, .8f, 5.0f}) {
            for (float phase = 0.0f; phase < 1.0f; phase += .0625f) {
                ChorusSetup setup = chorus_coefficients(.5f, rate, depth, phase, kBlock, kRate);
                float sweep = lerp(kChorusSweepMinMs, kChorusSweepMaxMs, depth) * ms_to_frames;
                for (Float3 delay : {setup.delay_left, setup.delay_right}) {
                    expect_all_ge(delay, kChorusDelayMs * ms_to_frames - 1e-3f, "min", depth, phase);
                    expect_all_le(delay, kChorusDelayMs * ms_to_frames + sweep + 1e-3f, "max", depth, phase);
                }
                // Where this block's linear move ends, the next block starts: no jump in the read position.
                ChorusSetup next = chorus_coefficients(.5f, rate, depth, phase + rate * kBlock / kRate, kBlock, kRate);
                expect_continuous(setup.delay_left, setup.step_left, next.delay_left, rate, phase);
                expect_continuous(setup.delay_right, setup.step_right, next.delay_right, rate, phase);
            }
        }
    }
    EXPECT_EQ(.5f * kWetHeadroom, chorus_coefficients(.5f, 1.0f, 1.0f, 0.0f, kBlock, kRate).blend);
    EXPECT_EQ(0.0f, chorus_coefficients(-1.0f, 1.0f, 1.0f, 0.0f, kBlock, kRate).blend);
    EXPECT_EQ(kWetHeadroom, chorus_coefficients(2.0f, 1.0f, 1.0f, 0.0f, kBlock, kRate).blend);
}

}  // namespace
}  // namespace zenezing
