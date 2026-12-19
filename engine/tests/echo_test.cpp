#include <gtest/gtest.h>

#include <cmath>
#include <string>
#include <utility>
#include <vector>

#include "dsp/echo.h"
#include "kernel_bus.h"
#include "test_signals.h"

namespace zenezing {
namespace {

using test::KernelBus;
constexpr int32_t kRingLength = 4096;  // ring_peak's window: the last 4096 written frames
constexpr int32_t kEchoInputFrames = 2000;
constexpr int32_t kEchoTailFrames = 30000;

// The kernel's Echo as one loop: both sides get `input` for kEchoInputFrames frames, then 0; Delay 100.37 frames,
// Feedback 1 (clamped to kEchoMaxFeedback), Dry 1, Wet 1, Tone 1, no Mode slot (a plain echo: no wow, no Ping-Pong).
// Returns the values written to the left line, which holds 5 s: frame n is written at index n.
std::vector<float> run_loop(float input, int32_t frames) {
    KernelBus bus(EffectKind::Echo, {100.37f * 1000.0f / KernelBus::kRate, 1.0f, 0.0f, 1.0f, 1.0f, 1.0f});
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

TEST(Echo, SoftKneeMatchesSoftClip) {
    for (int32_t i = 0; i <= 8000; i++) {
        float x = -4.0f + i * .001f;
        EXPECT_EQ(soft_knee(x, kSoftClipKnee), soft_clip(x)) << "x=" << x;  // same arithmetic: exact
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
        // Dry 0, Wet 1, Feedback 0, no Mode slot: the output is the read tap alone (× wet headroom, after the 60 Hz low cut).
        std::vector<float> left(static_cast<size_t>(frames)), right(static_cast<size_t>(frames));
        for (int32_t n = 0; n < frames; n++)
            left[n] = right[n] = .5f * static_cast<float>(std::sin(2.0 * test::kTestPi * 220.0 * n / rate));
        KernelBus bus(EffectKind::Echo, {from, 0.0f, 0.0f, 0.0f, 1.0f, 1.0f});
        bus.process(left.data(), right.data(), 0, jump);
        bus.set({to, 0.0f, 0.0f, 0.0f, 1.0f, 1.0f});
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
    KernelBus bus(EffectKind::Echo, {500.0f, 0.0f, 0.0f, 0.0f, 1.0f, 1.0f});
    std::vector<float> left(KernelBus::kBlock), right(KernelBus::kBlock);
    bus.process(left.data(), right.data(), 0, KernelBus::kBlock);
    double start = bus.state().delay;
    bus.set({520.0f, 0.0f, 0.0f, 0.0f, 1.0f, 1.0f});
    bus.process(left.data(), right.data(), 0, KernelBus::kBlock);
    EXPECT_EQ(0.0f, bus.state().fade) << "small change: crossfade";
    EXPECT_GT(bus.state().delay, start) << "small change: no glide";
    EXPECT_LE(bus.state().delay - start, KernelBus::kBlock * kEchoGlideMaxSlope) << "small change: faster than the glide";
}

}  // namespace
}  // namespace zenezing
