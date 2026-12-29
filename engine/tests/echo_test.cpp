#include <gtest/gtest.h>

#include <cmath>
#include <string>
#include <utility>
#include <vector>

#include "dsp/echo.h"
#include "kernel_bus.h"
#include "master_chain.h"
#include "test_signals.h"

namespace zenezing {
namespace {

using test::KernelBus;
constexpr int32_t kRingLength = 4096;  // ring_peak's window: the last 4096 written frames
constexpr int32_t kEchoInputFrames = 2000;
constexpr int32_t kEchoTailFrames = 30000;

// The kernel's Echo as one loop: both sides get `input` for kEchoInputFrames frames, then 0; Delay 100.37 frames,
// Feedback 1 (clamped to kEchoMaxFeedback), Dry 1, Wet 1, Tone 1, Mode 1 (Ping-Pong: no wow, so the delay stays; the
// repeats pass both lines in turn, each write through the same feedback and saturation).
// Returns the values written to the left line, which holds 5 s: frame n is written at index n.
std::vector<float> run_loop(float input, int32_t frames) {
    KernelBus bus(EffectKind::Echo, {100.37f * 1000.0f / KernelBus::kRate, 1.0f, 1.0f, 1.0f, 1.0f, 1.0f});
    std::vector<float> left(static_cast<size_t>(frames)), right(static_cast<size_t>(frames));
    for (int32_t n = 0; n < kEchoInputFrames; n++) left[n] = right[n] = input;
    bus.process(left.data(), right.data(), 0, frames);
    const float* line = bus.state().memory;
    std::vector<float> written(static_cast<size_t>(frames));
    for (int32_t n = 0; n < frames; n++) written[n] = line[n * 2];
    return written;
}

// Largest |value| among the last kRingLength values written before `frames`.
float ring_peak(const std::vector<float>& written, int32_t frames) {
    float result = 0.0f;
    for (int32_t n = frames - kRingLength > 0 ? frames - kRingLength : 0; n < frames; n++)
        result = std::fmax(result, std::fabs(written[n]));
    return result;
}

// Runs the glide from `from` toward `target` for `steps` frames; counts steps that reverse or pass the target.
double glide_run(double from, double target, double coefficient, int32_t steps, double& worst_step, int32_t& bad) {
    double direction = (target > from) - (target < from), value = from;
    worst_step = 0.0;
    bad = 0;
    for (int32_t i = 0; i < steps; i++) {
        double next = echo_glide(value, target, coefficient);
        worst_step = std::fmax(worst_step, std::fabs(next - value));
        if (direction * (next - value) < 0.0 || direction * (next - target) > 0.0) bad++;
        value = next;
    }
    return value;
}

TEST(Echo, FeedbackStaysBelowOne) {
    const float max = kEchoMaxFeedback;
    EXPECT_LT(max, 1.0f);
    for (float v : {-1.0f, 0.0f, .5f, .95f, 1.0f, 2.0f, 1e6f}) {
        float y = echo_feedback(v);
        EXPECT_GE(y, 0.0f) << "v=" << v;
        EXPECT_LE(y, max) << "v=" << v;
        EXPECT_LT(y, 1.0f) << "v=" << v;
    }
    // The clamp returns its bounds and in-range inputs unchanged, so these are exact.
    EXPECT_EQ(0.0f, echo_feedback(-1.0f));
    EXPECT_EQ(.5f, echo_feedback(.5f));
    EXPECT_EQ(max, echo_feedback(2.0f));

    // The kernel's loop: input 32 (then -32) for kEchoInputFrames, then 0.
    std::vector<float> pos = run_loop(32.0f, kEchoInputFrames + kEchoTailFrames);
    std::vector<float> neg = run_loop(-32.0f, kEchoInputFrames + kEchoTailFrames);
    float peak = 0.0f, mirror = 0.0f;
    for (size_t n = 0; n < pos.size(); n++) {
        peak = std::fmax(peak, std::fabs(pos[n]));
        mirror = std::fmax(mirror, std::fabs(pos[n] + neg[n]));
    }
    // Bit-exact: the first written sample is echo_saturate(32) (repeat still 0) and no later sample is larger.
    EXPECT_LT(peak, 1.0f) << "written value >= 1";
    EXPECT_EQ(echo_saturate(32.0f), peak) << "peak is not echo_saturate(32)";
    // Decay of the ring's peak at 15 000 and 30 000 frames after the input stops.
    EXPECT_LT(ring_peak(pos, kEchoInputFrames + 15000), 1e-3f);
    EXPECT_LT(ring_peak(pos, kEchoInputFrames + 30000), 1e-6f);
    // A dead loop (feedback 0) decays too, so the first repeat must be audible (0.5 only rules out a dead loop).
    float first_repeat = 0.0f;
    for (int32_t n = kEchoInputFrames; n < kEchoInputFrames + 400; n++) first_repeat = std::fmax(first_repeat, std::fabs(pos[n]));
    EXPECT_GT(first_repeat, .5f) << "dead loop";
    // Odd curve: the -32 run is the exact negation. IEEE rounding is sign-symmetric and every step of the loop is odd.
    EXPECT_EQ(0.0f, mirror) << "x = -32 is not the mirror of x = 32";
}

TEST(Echo, SaturateUnityBelowKneeAndBounded) {
    const float knee = kEchoSaturationKnee;
    for (float x : {0.0f, .3f, -.3f, knee, -knee}) EXPECT_EQ(x, echo_saturate(x)) << "x=" << x;  // unchanged: exact
    for (float x : {.8f, 1.0f, 2.0f, 10.0f, 32.0f, 1e6f}) {
        EXPECT_LT(std::fabs(echo_saturate(x)), 1.0f) << "x=" << x;
        EXPECT_LT(std::fabs(echo_saturate(-x)), 1.0f) << "x=" << x;
        EXPECT_EQ(-echo_saturate(x), echo_saturate(-x)) << "x=" << x;  // odd: exact
    }
    // Grid over [-40, 40]. The slope is 1 at the knee and falls above it; 1e-6 on |dS| − |dx| is about 16 ulp near 1.
    float previous_x = -40.0f, previous_y = echo_saturate(previous_x);
    for (int32_t i = 1; i <= 8000; i++) {
        float x = -40.0f + i * .01f;
        float y = echo_saturate(x);
        EXPECT_GE(y, previous_y) << "x=" << x;
        EXPECT_LE(std::fabs(y - previous_y), std::fabs(x - previous_x) + 1e-6f) << "x=" << x;
        previous_x = x;
        previous_y = y;
    }
}

TEST(Echo, HermiteExactAtNodesAndLinear) {
    float a = .2f, b = -.5f, c = .8f, d = .3f;
    EXPECT_EQ(b, hermite(a, b, c, d, 0.0f));  // t = 0 returns x0 exactly
    // t = 1 returns x1 up to the rounding of four float terms.
    EXPECT_NEAR(c, hermite(a, b, c, d, 1.0f), 1e-6f) << "t = 1";
    // The c2 term cancels only after rounding 2.5k, so the residual is about one ulp of k, not 0.
    for (float k : {.3f, -.7f, .9f})
        for (float t : {0.0f, .25f, .5f, .75f, 1.0f}) EXPECT_NEAR(k, hermite(k, k, k, k, t), 1e-6f) << "k=" << k << " t=" << t;
    for (float t : {0.0f, .25f, .5f, .75f, 1.0f}) EXPECT_NEAR(1.0f + t, hermite(0.0f, 1.0f, 2.0f, 3.0f, t), 1e-6f) << "ramp t=" << t;
}

TEST(Echo, ToneOpenIsUnfilteredAndMonotone) {
    EXPECT_EQ(1.0f, echo_tone_coefficient(1.0f, 48000));
    EXPECT_EQ(1.0f, echo_tone_coefficient(1.5f, 48000));
    EXPECT_NEAR(one_pole(kEchoToneDarkHz, 48000), echo_tone_coefficient(0.0f, 48000), 1e-6f);
    float previous = 0.0f;
    for (int32_t i = 0; i < 100; i++) {
        float c = echo_tone_coefficient(i * .01f, 48000);
        // Strictly increasing from 0; the smallest step is about 3e-3, far above float resolution.
        EXPECT_GT(c, previous) << "tone=" << i * .01f;
        EXPECT_LE(c, 1.0f) << "tone=" << i * .01f;
        previous = c;
    }
}

TEST(Echo, OnePoleRangeAndCap) {
    float previous = 0.0f;
    for (float hz : {20.0f, 60.0f, 1000.0f, 20000.0f}) {
        float a = one_pole(hz, 48000);
        EXPECT_GT(a, 0.0f) << "hz=" << hz;
        EXPECT_LT(a, 1.0f) << "hz=" << hz;
        EXPECT_GT(a, previous) << "hz=" << hz;
        previous = a;
    }
    // Cutoffs above 0.45 × rate (21 600 Hz at 48 kHz) are capped, so both calls compute the same value.
    EXPECT_EQ(one_pole(21600.0f, 48000), one_pole(30000.0f, 48000));
}

TEST(Echo, GlideNoJumpNoOvershoot) {
    double c = 1.0 - std::exp(-1.0 / (48000.0f * kEchoGlideSeconds));  // the Time glide coefficient, as the kernel computes it
    double max_step = kEchoGlideMaxSlope + 1e-9;  // the clamp gives exactly the slope limit; 1e-9 is double slack
    double up_worst = 0.0, down_worst = 0.0;
    int32_t up_bad = 0, down_bad = 0;
    double up = glide_run(24000.0, 48000.0, c, 100000, up_worst, up_bad);
    EXPECT_LE(up_worst, max_step) << "up: step above the slope limit";
    EXPECT_EQ(0, up_bad) << "up: reversed or past the target";
    EXPECT_LT(std::fabs(up - 48000.0), 1e-3) << "up: not within 1e-3 after 100 000 steps";
    double down = glide_run(up, 24000.0, c, 100000, down_worst, down_bad);
    EXPECT_LE(down_worst, max_step) << "down: step above the slope limit";
    EXPECT_EQ(0, down_bad) << "down: reversed or past the target";
    EXPECT_LT(std::fabs(down - 24000.0), 1e-3) << "down: not within 1e-3 after 100 000 steps";
    // Small change: the step is not clamped, so it is the one-pole step 10 × c.
    EXPECT_NEAR(10.0 * c, echo_glide(24000.0, 24010.0, c) - 24000.0, 1e-9);
}

TEST(Echo, TimeJumpCrossfadesTwoTaps) {
    constexpr int32_t rate = KernelBus::kRate, frames = 4 * rate,
                      jump = rate * 5 / 2 / KernelBus::kBlock * KernelBus::kBlock;  // a block start after 2.5 s
    constexpr int32_t settle = jump + 8 * KernelBus::kBlock;  // 43 ms later: past the kEchoJumpFadeMs crossfade
    for (std::pair<float, float> times : {std::pair<float, float>{500.0f, 2000.0f}, std::pair<float, float>{2000.0f, 500.0f}}) {
        float from = times.first, to = times.second;
        // Dry 0, Wet 1, Feedback 0, Mode 1 (Ping-Pong: no wow): the left output is the read tap of the mono
        // sum alone (× wet headroom, after the 60 Hz low cut).
        std::vector<float> left(static_cast<size_t>(frames)), right(static_cast<size_t>(frames));
        for (int32_t n = 0; n < frames; n++)
            left[n] = right[n] = .5f * static_cast<float>(std::sin(2.0 * test::kTestPi * 220.0 * n / rate));
        KernelBus bus(EffectKind::Echo, {from, 0.0f, 0.0f, 1.0f, 1.0f, 1.0f});
        bus.process(left.data(), right.data(), 0, jump);
        bus.set({to, 0.0f, 0.0f, 1.0f, 1.0f, 1.0f});
        bus.process(left.data(), right.data(), jump, settle - jump);
        std::string label = std::to_string(from) + " -> " + std::to_string(to) + " ms";
        // After the crossfade the tap sits at the new delay.
        EXPECT_EQ(0.0f, bus.state().fade) << label << ": crossfade not finished";
        EXPECT_NEAR(to * .001f * rate, bus.state().delay, .01) << label << ": delay";
        bus.process(left.data(), right.data(), settle, frames - settle);
        // No step: frame to frame the output moves no more than the sine's own slope (0.25 × 2π × 220 / 48000 ≈ 0.0072)
        // plus the fade's share; switching taps without the fade steps by up to 0.5.
        double worst = 0.0;
        for (int32_t n = jump - 1; n < frames - 1; n++) worst = std::fmax(worst, std::fabs(left[n + 1] - left[n]));
        EXPECT_LT(worst, .02) << label << ": step";
        // Never frozen: no 1 ms run of a constant output (a tap read at speed 0 holds one sample).
        int32_t run = 0, longest = 0;
        for (int32_t n = jump; n < frames - 1; n++) {
            run = std::fabs(left[n + 1] - left[n]) < 1e-6f ? run + 1 : 0;
            longest = run > longest ? run : longest;
        }
        EXPECT_LT(longest, rate / 1000) << label << ": frozen read";
        // The repeats go on at the new delay: RMS of the last 0.5 s near 0.25 / √2 = 0.18 (less the low cut's loss).
        double sum = 0.0;
        for (int32_t n = frames - rate / 2; n < frames; n++) sum += static_cast<double>(left[n]) * left[n];
        EXPECT_GT(std::sqrt(sum / (rate / 2)), .15) << label << ": silent";
    }

    // A change below kEchoJumpMs keeps the glide: no crossfade, the delay moves by at most one frame per frame.
    KernelBus bus(EffectKind::Echo, {500.0f, 0.0f, 0.0f, 1.0f, 1.0f, 1.0f});
    std::vector<float> left(KernelBus::kBlock), right(KernelBus::kBlock);
    bus.process(left.data(), right.data(), 0, KernelBus::kBlock);
    double start = bus.state().delay;
    bus.set({520.0f, 0.0f, 0.0f, 1.0f, 1.0f, 1.0f});
    bus.process(left.data(), right.data(), 0, KernelBus::kBlock);
    EXPECT_EQ(0.0f, bus.state().fade) << "small change: crossfade";
    EXPECT_GT(bus.state().delay, start) << "small change: no glide";
    EXPECT_LE(bus.state().delay - start, KernelBus::kBlock * kEchoGlideMaxSlope) << "small change: faster than the glide";
}

// The Time changed while the Echo is off, which cut a crossfade short: back on, it reads at the new Time from the first
// frame, with no rest of that crossfade and no way from the old Time.
TEST(Echo, BackFromOffItReadsAtTheNewTimeAtOnce) {
    // Feedback 0, Dry 1, Tone 1, Mode Tape.
    auto echo = [](float time_ms, float wet) { return std::vector<float>{time_ms, 0.0f, 1.0f, wet, 1.0f, 0.0f}; };
    KernelBus bus(EffectKind::Echo, echo(100.0f, 1.0f));
    std::vector<float> left(KernelBus::kBlock), right(KernelBus::kBlock);
    auto block = [&](const std::vector<float>& slots) {
        bus.set(slots);
        bus.process(left.data(), right.data(), 0, KernelBus::kBlock);
    };
    block(echo(100.0f, 1.0f));
    block(echo(300.0f, 1.0f));
    ASSERT_GT(bus.state().fade, 0.0f) << "the crossfade runs";
    block(echo(500.0f, 0.0f));
    block(echo(500.0f, 1.0f));
    EXPECT_EQ(0.0f, bus.state().fade) << "crossfade";
    EXPECT_EQ(.5 * KernelBus::kRate, bus.state().delay) << "delay";
}

// The Delay's Mix moved by a set_target under a ringing 220 Hz sine, on from its skip, up, down and off into it, at 96 and
// 128 frame blocks and at one the smoothing ends within (Mix 0 at once): no step above the largest slope the dry sine and the
// repeat have together, plus the wet gain's even way across the block. One wet gain per block stepped by .067 (host-asan,
// 2026-12-28).
TEST(Echo, MixMovesWithoutAStepAtABlockEdge) {
    constexpr float amplitude = .3f;
    constexpr int32_t rate = 48000, rounds = 6, max_blocks = 2000;
    constexpr float repeat_peak = 1.3f;  // the fixed low cut starts from rest: until it settles the repeat may pass the input's peak
    const double slope = amplitude * 2.0 * test::kTestPi * 220.0 / rate;
    const std::vector<float> clip = test::sine_clip(220.0, amplitude);
    const int32_t mix = test::kernel_id(chain::EngineParameter::DelayMix);
    for (int32_t block : {96, 128, 8192}) {
        test::MasterChain chain = test::MasterChain::neutral();
        chain.set(chain::EngineParameter::DelayTime, 50.0f);
        chain.set(chain::EngineParameter::DelayFeedback, 0.0f);
        std::unique_ptr<MixerKernel> kernel = chain.build(rate, block);
        kernel->start(0, test::held_voice(clip, 0));
        std::vector<float> output;
        test::append_render(*kernel, rate / 10, output);
        float worst_step = 0.0f, worst_excess = -1.0f;
        for (int32_t round = 0; round < rounds; round++) {
            for (float target : {1.0f, .3f, 1.0f, 0.0f}) {
                // Uneven lengths, so the change meets the sine at different phases.
                test::append_render(*kernel, 200 + round * 37, output);
                kernel->set_target(mix, target);
                for (int32_t i = 0; i * block < rate / 20 || (i < max_blocks && kernel->parameter(mix) != target); i++) {
                    const double before = kernel->parameter(mix) * kWetHeadroom;
                    const int32_t start = static_cast<int32_t>(output.size() / 2);
                    test::append_render(*kernel, block, output);
                    const double after = kernel->parameter(mix) * kWetHeadroom;
                    const double needed = slope * (1.0 + repeat_peak * std::fmax(before, after)) +
                                          amplitude * repeat_peak * std::fabs(after - before) / block;
                    const float step = test::max_step(output, start - 1);
                    worst_step = std::fmax(worst_step, step);
                    worst_excess = std::fmax(worst_excess, step - static_cast<float>(needed));
                }
                EXPECT_EQ(target, kernel->parameter(mix)) << "the change is over";
            }
        }
        EXPECT_GT(worst_step, slope * (1.0f + kWetHeadroom) * .9f) << "the sine and its repeat sound";
        EXPECT_LE(worst_excess, 1e-5f) << "block " << block << ": largest step " << worst_step;
    }
}

// The Delay alone (Dry 0, Mix 1, Feedback 0) under a ringing 440 Hz sine in the instrument chain; `mode` 0 Tape, 1 Ping-Pong
// (no wow). Measured on the left, whose repeats Mode changes only by the wow.
struct RepeatsOnly {
    static constexpr int32_t kRate = 48000;
    static constexpr float kAmplitude = .4f;
    std::vector<float> clip = test::sine_clip(440.0, kAmplitude);
    std::unique_ptr<MixerKernel> kernel;
    std::vector<float> output;
    int32_t block;

    RepeatsOnly(float time_ms, float mode, int32_t block_frames) : block(block_frames) {
        test::MasterChain chain = test::MasterChain::neutral();
        chain.set(chain::EngineParameter::DelayTime, time_ms);
        chain.set(chain::EngineParameter::DelayFeedback, 0.0f);
        chain.set(chain::EngineParameter::DelayMix, 1.0f);
        chain.set(chain::EngineParameter::DelayMode, mode);
        const BusDefinition& bus = chain::definition().buses[chain::kOutputBus];
        for (int32_t e = 0; e < bus.effect_count; e++)
            if (bus.effects[e].kind == EffectKind::Echo) chain.values[bus.effects[e].parameters[kEchoDrySlot]] = 0.0f;
        kernel = chain.build(kRate, block);
        kernel->start(0, test::held_voice(clip, 0));
    }

    const EffectState& echo() const { return kernel->effect_state(test::master_effect(4)); }
    void set(chain::EngineParameter parameter, float value) { kernel->set_target(test::kernel_id(parameter), value); }
    void run(int32_t blocks) {
        for (int32_t i = 0; i < blocks; i++) test::append_render(*kernel, block, output);
    }
    int32_t frames() const { return static_cast<int32_t>(output.size() / 2); }
    // The largest step of the steady repeats.
    static float own_step() { return kAmplitude * kWetHeadroom * static_cast<float>(2.0 * test::kTestPi * 440.0 / kRate); }
    // The longest way between two zero crossings from frame `from` on: 55 frames at read speed 1, longer as the read slows.
    int32_t longest_half_wave(int32_t from) const {
        int32_t last = from, longest = 0;
        for (int32_t n = from + 1; n < frames(); n++) {
            if ((output[static_cast<size_t>(n) * 2] < 0.0f) == (output[static_cast<size_t>(n - 1) * 2] < 0.0f)) continue;
            longest = n - last > longest ? n - last : longest;
            last = n;
        }
        return longest;
    }
};

// A Delay Time set by a set_target, as the app sets it: one crossfade, straight to the new Time, at read speed 1. The
// times hold whole cycles of the sine, so old and new tap are in phase and the repeats go on as if nothing happened; a tap
// at a time between, a slowed or a sped-up read bends the wave. With the smoothed Time (host-asan, 2026-12-28) half a wave
// took up to 311 frames for 55, and the step was up to 1.9 times the sine's own.
TEST(Echo, TimeTargetTakesOneCrossfadeAtReadSpeedOne) {
    for (int32_t block : {96, 128}) {
        for (std::pair<float, float> times : {std::pair<float, float>{500.0f, 700.0f}, std::pair<float, float>{700.0f, 500.0f},
                                              std::pair<float, float>{500.0f, 1000.0f}}) {
            const std::string label = std::to_string(times.first) + " to " + std::to_string(times.second) + " ms, block " +
                                      std::to_string(block);
            RepeatsOnly delay(times.first, 1.0f, block);
            delay.run(RepeatsOnly::kRate * 3 / 2 / block);
            const int32_t change = delay.frames();
            delay.set(chain::EngineParameter::DelayTime, times.second);
            int32_t crossfades = 0, wrong_tap_blocks = 0;
            float last_fade = 0.0f;
            for (int32_t i = 0; i < RepeatsOnly::kRate / 2 / block; i++) {
                delay.run(1);
                const float fade = delay.echo().fade;
                if (fade > last_fade) crossfades++;
                last_fade = fade;
                if (std::fabs(times.second * .001f * RepeatsOnly::kRate - delay.echo().delay) > .01) wrong_tap_blocks++;
            }
            EXPECT_EQ(1, crossfades) << label;
            EXPECT_EQ(0, wrong_tap_blocks) << label << ": the new tap is not at the new Time";
            EXPECT_EQ(0.0f, last_fade) << label;
            EXPECT_LE(delay.longest_half_wave(change - 200), 57) << label;
            EXPECT_LE(test::max_step(delay.output, change - 1), RepeatsOnly::own_step() * 1.02f) << label;
            EXPECT_GT(test::max_step(delay.output, change - 1), RepeatsOnly::own_step() * .9f) << label << ": the repeats sound";
        }
    }
}

// A new Time while one is on its way: during a crossfade both taps stay where they are until its end, then one more change
// goes straight to the newest Time (the ones between are never read); during a glide the read turns to the newest Time from
// where it is, gliding on, or by a crossfade when that is far.
TEST(Echo, TimeTargetMovedDuringAChangeGoesToTheNewest) {
    constexpr int32_t block = 96;
    const float frames_per_ms = RepeatsOnly::kRate * .001f;
    const auto time = chain::EngineParameter::DelayTime;
    RepeatsOnly fading(500.0f, 1.0f, block);
    fading.run(RepeatsOnly::kRate * 3 / 2 / block);
    int32_t change = fading.frames();
    fading.set(time, 700.0f);
    fading.run(4);
    fading.set(time, 850.0f);
    fading.run(4);
    fading.set(time, 1000.0f);
    fading.run(4);
    EXPECT_GT(fading.echo().fade, 0.0f) << "24 ms: still the first crossfade";
    EXPECT_NEAR(700.0f * frames_per_ms, fading.echo().delay, .01);
    fading.run(2);
    EXPECT_GT(fading.echo().fade, .5f) << "28 ms: the second crossfade";
    EXPECT_NEAR(700.0f * frames_per_ms, fading.echo().fade_delay, .01);
    EXPECT_NEAR(1000.0f * frames_per_ms, fading.echo().delay, .01);
    fading.run(100);
    EXPECT_EQ(0.0f, fading.echo().fade);
    EXPECT_NEAR(1000.0f * frames_per_ms, fading.echo().delay, .01);
    EXPECT_LE(test::max_step(fading.output, change - 1), RepeatsOnly::own_step() * 1.02f);

    RepeatsOnly gliding(500.0f, 1.0f, block);
    gliding.run(RepeatsOnly::kRate * 3 / 2 / block);
    change = gliding.frames();
    gliding.set(time, 550.0f);
    gliding.run(10);
    const double on_its_way = gliding.echo().delay;
    EXPECT_GT(on_its_way, 500.0f * frames_per_ms + 100.0f);
    EXPECT_LT(on_its_way, 550.0f * frames_per_ms - 100.0f);
    gliding.set(time, 480.0f);  // near: the glide turns
    gliding.run(1);
    EXPECT_EQ(0.0f, gliding.echo().fade);
    EXPECT_LT(gliding.echo().delay, on_its_way);
    EXPECT_GT(gliding.echo().delay, on_its_way - block * static_cast<double>(kEchoGlideMaxSlope));
    const double turned = gliding.echo().delay;
    gliding.set(time, 1000.0f);  // far: a crossfade from where the read is
    gliding.run(1);
    EXPECT_GT(gliding.echo().fade, .5f);
    EXPECT_NEAR(turned, gliding.echo().fade_delay, 1e-6);
    EXPECT_NEAR(1000.0f * frames_per_ms, gliding.echo().delay, .01);
    gliding.run(100);
    // The glide reads at most at double speed; the taps may meet out of phase, the crossfade spreads that over its length.
    const float fade_share = 2.0f * RepeatsOnly::kAmplitude * kWetHeadroom * 1.5f / (kEchoJumpFadeMs * frames_per_ms);
    EXPECT_LE(test::max_step(gliding.output, change - 1), RepeatsOnly::own_step() * 2.0f + fade_share);
}

// Mode moved from Tape to Ping-Pong and back by a set_target, at different points of the wow: the wow's offset moves
// across the block from the last block's depth, so the repeat makes no step at an edge. With the new depth from a block's
// first frame on, the read jumped by up to 30 frames there: a step of .30 (host-asan, 2026-12-28).
TEST(Echo, ModeMovesTheTapeWowWithoutAStepAtABlockEdge) {
    const float wow_depth = kEchoWowDepthMs * .001f * RepeatsOnly::kRate;
    for (int32_t block : {96, 128}) {
        RepeatsOnly delay(500.0f, 0.0f, block);
        delay.run(RepeatsOnly::kRate / block);
        const int32_t mode = test::kernel_id(chain::EngineParameter::DelayMode);
        float worst_step = 0.0f, worst_excess = -1.0f, last_speed = 1.0f;
        for (int32_t round = 0; round < 24; round++) {
            const float target = round % 2 == 0 ? 1.0f : 0.0f;
            delay.run(20 + round * 3);
            delay.set(chain::EngineParameter::DelayMode, target);
            for (int32_t i = 0; i < 30; i++) {
                const float before = delay.kernel->parameter(mode);
                const int32_t start = delay.frames();
                delay.run(1);
                // Read speed: 1, the wow's own slope at full depth, and the depth's even way across the block.
                const float speed = 1.0f + wow_depth * kPi * 2.0f * kEchoWowRateHz / RepeatsOnly::kRate +
                                    wow_depth * std::fabs(delay.kernel->parameter(mode) - before) / static_cast<float>(block);
                const float step = test::max_step(delay.output, start - 1);
                worst_step = std::fmax(worst_step, step);
                // The step onto a block's first frame is still at the last block's speed.
                worst_excess = std::fmax(worst_excess, step - RepeatsOnly::own_step() * std::fmax(speed, last_speed));
                last_speed = speed;
            }
        }
        EXPECT_GT(worst_step, RepeatsOnly::own_step() * .9f) << "the repeats sound";
        EXPECT_LE(worst_excess, 1e-5f) << "block " << block << ": largest step " << worst_step;
    }
}

// The ends of the line, Time far below and far above it, with the Tape wow and Mode moving its depth: the read stays
// between the newest frames a Hermite read may touch and the oldest ones not yet overwritten, so it never crosses the write
// position, where frames 5 s apart meet (221.3 Hz: out of phase there) and the repeat would step.
TEST(Echo, TimeAtTheEndsOfTheLineNeverCrossesTheWritePosition) {
    constexpr int32_t rate = KernelBus::kRate, block = KernelBus::kBlock, frames = rate * 12 / block * block;
    const float sine_step = .5f * kWetHeadroom * static_cast<float>(2.0 * test::kTestPi * 221.3 / rate);
    for (float time_ms : {0.0f, 1e6f}) {
        std::vector<float> left(static_cast<size_t>(frames)), right(static_cast<size_t>(frames));
        for (int32_t n = 0; n < frames; n++)
            left[n] = right[n] = .5f * static_cast<float>(std::sin(2.0 * test::kTestPi * 221.3 * n / rate));
        KernelBus bus(EffectKind::Echo, {time_ms, 0.0f, 0.0f, 1.0f, 1.0f, 0.0f});
        for (int32_t start = 0; start < frames; start += block) {
            // Tape and Ping-Pong in turn, every fifth block: the wow's depth moves both ways at every point of its cycle.
            bus.set({time_ms, 0.0f, 0.0f, 1.0f, 1.0f, start / block / 5 % 2 == 0 ? 0.0f : 1.0f});
            bus.process(left.data(), right.data(), start, block);
        }
        const int32_t from = rate * 11 / 2;  // the line is full
        float worst = 0.0f, loudest = 0.0f;
        for (int32_t n = from; n < frames; n++) {
            worst = std::fmax(worst, std::fabs(left[n] - left[n - 1]));
            loudest = std::fmax(loudest, std::fabs(left[n]));
        }
        EXPECT_GT(loudest, .5f * kWetHeadroom * .8f) << "Time " << time_ms << ": the repeats sound";
        EXPECT_LE(worst, sine_step * 1.4f) << "Time " << time_ms;  // 72 frames of wow within a block of 256
    }
}

// The Delay under a sustained 440 Hz sine in the instrument chain. What moves in its line is heard one Time later, so every
// frame counts, on both sides.
struct MovedLine {
    static constexpr int32_t kRate = 48000;
    int32_t block;
    float amplitude;
    std::vector<float> clip = test::sine_clip(440.0, amplitude);
    std::unique_ptr<MixerKernel> kernel;
    std::vector<float> output;

    MovedLine(float feedback, float mode, float mix, int32_t block_frames, float sine_amplitude = .2f)
        : block(block_frames), amplitude(sine_amplitude) {
        test::MasterChain chain = test::MasterChain::neutral();
        chain.set(chain::EngineParameter::DelayTime, 110.0f);
        chain.set(chain::EngineParameter::DelayFeedback, feedback);
        chain.set(chain::EngineParameter::DelayMode, mode);
        chain.set(chain::EngineParameter::DelayMix, mix);
        kernel = chain.build(kRate, block);
        kernel->start(0, test::held_voice(clip, 0));
        test::append_render(*kernel, 2 * kRate, output);
    }

    // The largest jump while `parameter` goes through `targets`, `hold_frames` each, and in the second after them.
    float worst_jump(chain::EngineParameter parameter, const std::vector<float>& targets, int32_t hold_frames) {
        const size_t start = output.size() / 2;
        for (float target : targets) {
            kernel->set_target(test::kernel_id(parameter), target);
            for (int32_t frames = 0; frames < hold_frames; frames += block) test::append_render(*kernel, block, output);
        }
        test::append_render(*kernel, kRate, output);
        float worst = 0.0f;
        for (size_t n = start; n + 1 < output.size() / 2; n++)
            worst = std::fmax(worst, std::fmax(test::jump_at(output, n, 0), test::jump_at(output, n, 1)));
        return worst;
    }

    // Half the change of slope when a gain goes by `change` over one block, on a line signal of up to 1 (its limit), and
    // with it the wow by its whole depth, which reads the sine that much faster.
    float needed(float change) const {
        const float own_step = static_cast<float>(2.0 * test::kTestPi * 440.0 / kRate);
        return .5f * change * (1.0f + amplitude * own_step * kEchoWowDepthMs * .001f * kRate) / static_cast<float>(block);
    }
};

// A drag of 5 % per step from 0.
const std::vector<float> kDrag = {.05f, .1f, .15f, .2f, .25f, .3f, .35f, .4f, .45f, .5f, .55f, .6f, .65f, .7f, .75f, .8f, .85f, .9f};

// Mode at once between Tape and Ping-Pong and part of the way, then by 5 % per 16 ms.
TEST(Echo, ModeMovesWithoutAStepInTheRepeats) {
    for (int32_t block : {96, 128}) {
        MovedLine line(0.0f, 0.0f, 1.0f, block);
        const auto mode = chain::EngineParameter::DelayMode;
        EXPECT_LE(line.worst_jump(mode, {1.0f, 0.0f, 1.0f, .3f, 1.0f, 0.0f}, 5000), line.needed(1.0f)) << "block " << block;
        EXPECT_LE(line.worst_jump(mode, kDrag, 768), line.needed(.05f)) << "drag, block " << block;
    }
}

// Feedback at once up and down in Ping-Pong (no wow), then by 5 % per 16 ms.
TEST(Echo, FeedbackMovesWithoutAStepInTheRepeats) {
    for (int32_t block : {96, 128}) {
        MovedLine line(0.0f, 1.0f, 1.0f, block);
        const auto feedback = chain::EngineParameter::DelayFeedback;
        EXPECT_LE(line.worst_jump(feedback, {.9f, 0.0f, .9f, .3f, .9f, 0.0f}, 24100), line.needed(1.0f)) << "block " << block;
        EXPECT_LE(line.worst_jump(feedback, kDrag, 768), line.needed(.05f)) << "drag, block " << block;
    }
}

// Mix to 0 and back in Ping-Pong with Feedback on: the skip writes the plain input into the line, so its start and its end
// are heard in the repeats when Mix comes back within a Time.
TEST(Echo, OffAndOnInPingPongMakesNoStepInTheRepeats) {
    for (int32_t block : {96, 128}) {
        MovedLine line(.5f, 1.0f, 0.0f, block);
        EXPECT_LE(line.worst_jump(chain::EngineParameter::DelayMix, {1.0f, 0.0f, 1.0f, 0.0f, 1.0f}, 24100), line.needed(1.0f))
            << "block " << block;
    }
}

// The same with an input above the line's saturation knee: the skip writes it saturated too, or the line, and one Time later
// the repeat, jumps where the skip starts and ends (by .035 with the input as it is; host-asan, 2026-12-28).
TEST(Echo, OffAndOnUnderALoudInputMakesNoStepInTheRepeats) {
    constexpr float loud = .95f;
    const auto mix = chain::EngineParameter::DelayMix;
    for (int32_t block : {96, 128}) {
        MovedLine at_rest(0.0f, 1.0f, 1.0f, block, loud), line(0.0f, 1.0f, 0.0f, block, loud);
        // The line's knee and the cut at 0 dBFS bend a loud sine at rest too; on top half the change of slope of Mix's way
        // over one block.
        const float allowed = at_rest.worst_jump(mix, {1.0f}, 24100) + .5f / static_cast<float>(block);
        EXPECT_LE(line.worst_jump(mix, {1.0f, 0.0f, 1.0f, 0.0f, 1.0f, 0.0f, 1.0f}, 24100), allowed) << "block " << block;
        RecordProperty("allowed_" + std::to_string(block), std::to_string(allowed));
    }
}

// The first block after a configure has the Mode it is set to: in Ping-Pong without feedback nothing enters the right line,
// so the right side is the dry sine from the first frame on.
TEST(Echo, FirstNoteInPingPongStartsInPingPong) {
    const MovedLine wet(0.0f, 1.0f, 1.0f, 96), dry(0.0f, 1.0f, 0.0f, 96);
    int32_t uneven = 0;
    float repeats = 0.0f;
    for (size_t n = 0; n < wet.output.size() / 2; n++) {
        if (wet.output[n * 2 + 1] != dry.output[n * 2 + 1]) uneven++;
        repeats = std::fmax(repeats, std::fabs(wet.output[n * 2] - dry.output[n * 2]));
    }
    EXPECT_GT(repeats, .05f) << "the left repeats sound";
    EXPECT_EQ(0, uneven) << "frames with something on the right";
}

}  // namespace
}  // namespace zenezing
