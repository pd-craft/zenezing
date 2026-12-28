#include <gtest/gtest.h>

#include <cmath>
#include <functional>
#include <memory>
#include <utility>
#include <vector>

#include "dsp/chorus.h"
#include "master_chain.h"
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

// A 440 Hz sine at .4 ringing through the Chorus in the instrument chain; `move` sets targets before each block. Returns
// the largest step above what the block needs: the sine's own, read at the speed the sweep's way across the block asks for
// (Rate .8 Hz included), plus the blend's even way.
struct MovedChorus {
    static constexpr float kAmplitude = .4f;
    static constexpr float kRounding = 1e-4f;  // the taps' read positions are floats: 1/1024 frame at the line's end
    int32_t block;
    std::vector<float> clip = test::sine_clip(440.0, kAmplitude);
    std::unique_ptr<MixerKernel> kernel;
    std::vector<float> output;
    float worst_step = 0.0f, worst_excess = -1.0f;

    MovedChorus(float mix, float depth, int32_t block_frames) : block(block_frames) {
        test::MasterChain chain = test::MasterChain::neutral();
        chain.set(chain::EngineParameter::ChorusMix, mix);
        chain.set(chain::EngineParameter::ChorusDepth, depth);
        kernel = chain.build(kRate, block);
        kernel->start(0, test::looping_voice(clip, 0));
        test::append_render(*kernel, kRate / 10, output);
    }

    static float own_step() { return kAmplitude * static_cast<float>(2.0 * test::kTestPi * 440.0 / kRate); }
    float value(chain::EngineParameter parameter) const { return kernel->parameter(test::kernel_id(parameter)); }

    void run(int32_t blocks) {
        for (int32_t i = 0; i < blocks; i++) {
            const float depth = value(chain::EngineParameter::ChorusDepth), mix = value(chain::EngineParameter::ChorusMix);
            const int32_t start = static_cast<int32_t>(output.size() / 2);
            test::append_render(*kernel, block, output);
            const float step = test::max_step(output, start - 1), frames = static_cast<float>(block);
            const float sweep_way = (kChorusSweepMaxMs - kChorusSweepMinMs) * std::fabs(value(chain::EngineParameter::ChorusDepth) - depth);
            const float speed = 1.0f + sweep_way * .001f * kRate / frames + kChorusSweepMaxMs * .001f * kPi * .8f;
            const float blend_way = kWetHeadroom * std::fabs(value(chain::EngineParameter::ChorusMix) - mix) / frames;
            worst_step = std::fmax(worst_step, step);
            worst_excess = std::fmax(worst_excess, step - own_step() * speed - 2.0f * kAmplitude * blend_way);
        }
    }
    void move(chain::EngineParameter parameter, float target, int32_t blocks) {
        kernel->set_target(test::kernel_id(parameter), target);
        run(blocks);
    }
};

// Mix moved by a set_target, on from the skip, up, down and off into it, also at a block the smoothing ends within (Mix 0
// at once): no step above the sine's own and the blend's even way across the block. One blend per block stepped by .10 (host-asan, 2026-12-28).
TEST(Chorus, MixMovesWithoutAStepAtABlockEdge) {
    for (int32_t block : {96, 128, 8192}) {
        MovedChorus chorus(0.0f, .5f, block);
        const auto mix = chain::EngineParameter::ChorusMix;
        for (int32_t round = 0; round < 6; round++) {
            for (float target : {1.0f, .3f, 1.0f, 0.0f}) {
                // Uneven lengths, so the change meets the sine at different phases.
                test::append_render(*chorus.kernel, 200 + round * 37, chorus.output);
                chorus.move(mix, target, kRate / 20 / block + 1);
                for (int32_t i = 0; i < 2000 && chorus.value(mix) != target; i++) chorus.run(1);
                EXPECT_EQ(target, chorus.value(mix)) << "the change is over";
            }
        }
        EXPECT_GT(chorus.worst_step, MovedChorus::own_step() * .9f) << "the sine sounds";
        EXPECT_LE(chorus.worst_excess, MovedChorus::kRounding) << "block " << block << ": largest step " << chorus.worst_step;
    }
}

// Depth moved by a set_target at Mix 1, at once and by a drag of 5 % per 16 ms, both ways: every tap goes on from where the
// last block left it, so there is no step at an edge. With the new Depth from a block's first frame on (host-asan,
// 2026-12-28) at once stepped by .27 and the drag by .06, for .023 of the sine's own.
TEST(Chorus, DepthMovesTheTapsWithoutAStepAtABlockEdge) {
    const auto depth = chain::EngineParameter::ChorusDepth;
    for (int32_t block : {96, 128}) {
        MovedChorus at_once(1.0f, 0.0f, block), dragged(1.0f, 0.0f, block);
        for (int32_t round = 0; round < 6; round++) {
            test::append_render(*at_once.kernel, 200 + round * 37, at_once.output);
            for (float target : {1.0f, 0.0f}) at_once.move(depth, target, 40);
            for (int32_t i = 1; i <= 40; i++)
                dragged.move(depth, .05f * static_cast<float>(i <= 20 ? i : 40 - i), kRate * 16 / 1000 / block);
        }
        for (const MovedChorus* chorus : {&at_once, &dragged}) {
            const char* way = chorus == &at_once ? "at once" : "a drag";
            EXPECT_GT(chorus->worst_step, MovedChorus::own_step() * .8f) << way << ": the sine sounds";
            EXPECT_LE(chorus->worst_excess, MovedChorus::kRounding)
                << way << ", block " << block << ": largest step " << chorus->worst_step;
        }
    }
}

// The taps' reach when a block starts from another Depth's sweep: at both ends of Depth and Rate, for the longest and the
// shortest block, every read delay of the block stays within kChorusDelayMs and the longest sweep: inside the line, and
// behind the newest frame a Hermite read may touch.
TEST(Chorus, TapsStayInTheLineWhenTheSweepMoves) {
    for (int32_t rate : {8000, 44100, 48000, 96000}) {
        const float ms_to_frames = static_cast<float>(rate) * .001f, line = std::floor(kChorusLineSeconds * static_cast<float>(rate));
        const float shortest = kChorusDelayMs * ms_to_frames, longest = shortest + kChorusSweepMaxMs * ms_to_frames;
        ASSERT_GE(shortest, static_cast<float>(kHermiteMinDelayFrames));
        ASSERT_LE(longest, line - static_cast<float>(kHermiteMinDelayFrames));
        for (int32_t frames : {1, 96, 128, 256}) {
            for (float from_ms : {kChorusSweepMinMs, kChorusSweepMaxMs}) {
                for (float depth : {0.0f, 1.0f}) {
                    for (float lfo_hz : {.1f, kChorusMaxRateHz}) {
                        for (float phase = 0.0f; phase < 1.0f; phase += .03125f) {
                            const ChorusSetup setup =
                                chorus_coefficients(1.0f, lfo_hz, depth, phase, frames, rate, from_ms * ms_to_frames);
                            for (int32_t n : {0, frames}) {
                                const float at = static_cast<float>(n);
                                for (std::pair<Float3, Float3> side : {std::pair<Float3, Float3>{setup.delay_left, setup.step_left},
                                                                       std::pair<Float3, Float3>{setup.delay_right, setup.step_right}}) {
                                    const Float3 delay{side.first.x + at * side.second.x, side.first.y + at * side.second.y,
                                                       side.first.z + at * side.second.z};
                                    expect_all_ge(delay, shortest - 1e-2f, "min", depth, phase);
                                    expect_all_le(delay, longest + 1e-2f, "max", depth, phase);
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

}  // namespace
}  // namespace zenezing
