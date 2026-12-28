#include <gtest/gtest.h>

#include <cmath>
#include <memory>
#include <vector>

#include "dsp/reverb.h"
#include "fdn_loop.h"
#include "kernel_bus.h"
#include "master_chain.h"
#include "test_signals.h"

namespace zenezing {
namespace {

using test::FdnLoop;
constexpr int32_t kRate = 48000;
constexpr int32_t kDecayFrames = 120000;  // 2.5 s: the last decay window ends here
constexpr int32_t kWindowFrames = 4800;   // 0.1 s

// The kernel's Reverb loop from a cleared state, Shimmer 0.
void run(int32_t rate, int32_t frames, double clock, const FdnLoop::Signal& input, const FdnLoop::Signal& freeze, float size,
         float decay, float pre_delay_ms, float tone, float mix, std::vector<float>& left, std::vector<float>& right) {
    FdnLoop loop(rate, clock);
    loop.run(0, frames, input, freeze, test::zero_signal, size, decay, pre_delay_ms, tone, mix, left, right);
}

// Impulse response at Size `size`, Decay `decay`, Tone 1, Mix 1, Pre-delay 0, no freeze, 2.5 s.
void decay_run(float size, float decay, std::vector<float>& left, std::vector<float>& right) {
    left.assign(kDecayFrames, 0.0f);
    right.assign(kDecayFrames, 0.0f);
    run(kRate, kDecayFrames, 0.0, test::impulse_signal, test::zero_signal, size, decay, 0.0f, 1.0f, 1.0f, left, right);
}

// Levels of the 22 windows of 0.1 s from 0.3 s to 2.5 s, and their centres in seconds.
void decay_levels(const std::vector<float>& left, const std::vector<float>& right, std::vector<double>& levels,
                  std::vector<double>& centres) {
    test::window_levels(left, right, 14400, kWindowFrames, 22, kRate, levels, centres);
}

Float4 lanes(const std::vector<float>& values, int32_t offset) {
    return Float4{values[offset], values[offset + 1], values[offset + 2], values[offset + 3]};
}

double square(Float4 v) {
    return static_cast<double>(v.x) * v.x + static_cast<double>(v.y) * v.y + static_cast<double>(v.z) * v.z +
           static_cast<double>(v.w) * v.w;
}

void expect_lanes(Float4 expected, Float4 actual, float tolerance, const char* label, int32_t trial) {
    EXPECT_NEAR(expected.x, actual.x, tolerance) << label << ", trial " << trial;
    EXPECT_NEAR(expected.y, actual.y, tolerance) << label << ", trial " << trial;
    EXPECT_NEAR(expected.z, actual.z, tolerance) << label << ", trial " << trial;
    EXPECT_NEAR(expected.w, actual.w, tolerance) << label << ", trial " << trial;
}

// First frame after frame 0 whose output is audible (above 1e-6 on either channel), or -1.
int32_t onset(const std::vector<float>& left, const std::vector<float>& right) {
    for (size_t n = 1; n < left.size(); n++)
        if (std::fabs(left[n]) > 1e-6f || std::fabs(right[n]) > 1e-6f) return static_cast<int32_t>(n);
    return -1;
}

TEST(Reverb, Hadamard8OrthonormalAndSelfInverse) {
    std::vector<float> values = test::noise(64, 1.0f, 12345);  // 8 trials of 8 lanes in [-1, 1]
    for (int32_t trial = 0; trial < 8; trial++) {
        Float4 a = lanes(values, trial * 8), b = lanes(values, trial * 8 + 4);
        Float4 x = a, y = b;
        hadamard8(x, y);
        // Orthonormal: energy kept, up to float rounding (about 1e-7 relative).
        EXPECT_NEAR(1.0, (square(x) + square(y)) / (square(a) + square(b)), 1e-6) << "energy, trial " << trial;
        hadamard8(x, y);
        // Self-inverse: two passes return the input up to float rounding.
        expect_lanes(a, x, 1e-6f, "inverse a", trial);
        expect_lanes(b, y, 1e-6f, "inverse b", trial);
    }
}

TEST(Reverb, Hadamard8ImpulseSpreadsEvenly) {
    Float4 a{1.0f, 0.0f, 0.0f, 0.0f}, b{0.0f, 0.0f, 0.0f, 0.0f};
    hadamard8(a, b);
    // Every output is ±1/√8; the constant is 1/√8 rounded to float (about 6e-9 off).
    double magnitude = 1.0 / std::sqrt(8.0);
    for (float lane : {a.x, a.y, a.z, a.w, b.x, b.y, b.z, b.w}) EXPECT_NEAR(magnitude, std::fabs(lane), 1e-7);
}

TEST(Reverb, LineGainMatchesT60) {
    for (float s : {.01f, .05f, .127f}) {
        for (float t : {.2f, 2.0f, 30.0f}) {
            float gain = reverb_line_gain(s, t);
            // -60 dB after T: gain^(T/s) = 0.001; a float gain raised to T/s ≤ 3000 is off by at most about 2e-4 relative.
            EXPECT_NEAR(1.0, std::pow(static_cast<double>(gain), t / static_cast<double>(s)) / .001, 5e-4) << "s=" << s << " T=" << t;
            EXPECT_GT(gain, 0.0f) << "s=" << s << " T=" << t;
            EXPECT_LE(gain, kReverbFreezeGain) << "s=" << s << " T=" << t;
        }
        float previous = -1.0f;  // gains are positive: the first step is always up
        for (float t : {0.0f, .2f, 2.0f, 30.0f}) {
            float gain = reverb_line_gain(s, t);
            EXPECT_GT(gain, previous) << "s=" << s << " T=" << t;
            previous = gain;
        }
    }
    // T ≤ 0: the decay is guarded (kMinDecaySeconds), so the gain stays finite in [0, 1).
    for (float t : {0.0f, -1.0f}) {
        float gain = reverb_line_gain(.127f, t);
        EXPECT_TRUE(std::isfinite(gain)) << "T=" << t;
        EXPECT_GE(gain, 0.0f) << "T=" << t;
        EXPECT_LT(gain, 1.0f) << "T=" << t;
    }
    EXPECT_LT(kReverbFreezeGain, 1.0f);
}

TEST(Reverb, SizeScaleRange) {
    // Saturated at both ends; 0.25 + 0.75 × 0 and 0.25 + 0.75 × 1 are exact in float.
    EXPECT_EQ(kReverbSizeMinScale, reverb_size_scale(0.0f));
    EXPECT_EQ(kReverbSizeMinScale, reverb_size_scale(-1.0f));
    EXPECT_EQ(1.0f, reverb_size_scale(1.0f));
    EXPECT_EQ(1.0f, reverb_size_scale(2.0f));
    float previous = reverb_size_scale(0.0f);
    for (int32_t i = 1; i <= 1000; i++) {
        float scale = reverb_size_scale(i / 1000.0f);
        EXPECT_GT(scale, previous) << "size " << i / 1000.0f;
        previous = scale;
    }
}

TEST(Reverb, ToneCoefficientRangeAndMonotone) {
    float previous = 0.0f;
    for (int32_t i = 0; i <= 100; i++) {
        float c = reverb_tone_coefficient(i / 100.0f, kRate);
        EXPECT_GT(c, 0.0f) << "tone " << i;
        EXPECT_LT(c, 1.0f) << "tone " << i;
        if (i > 0) EXPECT_GT(c, previous) << "tone " << i;
        previous = c;
    }
    EXPECT_NEAR(one_pole(kReverbToneDarkHz, kRate), reverb_tone_coefficient(0.0f, kRate), 1e-6f) << "tone 0";
    EXPECT_NEAR(one_pole(kReverbToneOpenHz, kRate), reverb_tone_coefficient(1.0f, kRate), 1e-6f) << "tone 1";
    // Outside 0…1 the tone saturates: the same arithmetic, so exact.
    EXPECT_EQ(reverb_tone_coefficient(0.0f, kRate), reverb_tone_coefficient(-1.0f, kRate));
    EXPECT_EQ(reverb_tone_coefficient(1.0f, kRate), reverb_tone_coefficient(2.0f, kRate));
}

TEST(Reverb, FreezeRampFiftyMilliseconds) {
    float step = 1.0f / (kReverbFreezeSeconds * kRate);  // the step fdn_coefficients uses
    for (bool up : {true, false}) {
        float target = up ? 1.0f : 0.0f, freeze = up ? 0.0f : 1.0f;
        for (int32_t i = 0; i < 2400; i++) {  // 0.05 s at 48 kHz
            float next = reverb_freeze_ramp(freeze, target, step);
            EXPECT_GE(next, 0.0f) << (up ? "up " : "down ") << i;
            EXPECT_LE(next, 1.0f) << (up ? "up " : "down ") << i;
            if (up)
                EXPECT_GE(next, freeze) << "up " << i;
            else
                EXPECT_LE(next, freeze) << "down " << i;
            freeze = next;
        }
        // The clamp lands on the target at step 2400; 1e-4 covers only the rounding of the running sum.
        EXPECT_NEAR(target, freeze, 1e-4f) << (up ? "up" : "down") << " after 2400 steps";
    }
}

TEST(Reverb, FdnLayoutFitsEveryRate) {
    for (int32_t rate : {22050, 44100, 48000, 96000, 192000}) {
        int32_t line = fdn_line_frames(rate), pre = fdn_pre_frames(rate);
        EXPECT_EQ(0, pre % line) << "rate " << rate << ": the ring is whole lines";
        // 300 ms of pre-delay plus two frames of read margin (the pre-delay is clamped to pre − 2).
        EXPECT_GE(static_cast<double>(pre), .3 * rate + 2) << "rate " << rate << ": pre-delay";
        // The longest line (127.3 ms) plus the modulation depth (0.5 ms), each rounded up, plus 4 frames of read margin.
        EXPECT_GE(static_cast<double>(line), .1273 * rate + .0005 * rate) << "rate " << rate << ": line";
        EXPECT_EQ((pre + 4 * line) * 2, fdn_memory_floats(rate)) << "rate " << rate << ": memory";
    }
}

TEST(Reverb, FdnEnergyDecaysWithoutFreeze) {
    std::vector<float> left, right;
    decay_run(.5f, 2.0f, left, right);
    std::vector<double> levels, centres;
    decay_levels(left, right, levels, centres);
    // Non-increasing; Decay 2 s falls 3 dB per 0.1 s window, 1e-3 dB only allows float noise.
    for (size_t k = 1; k < levels.size(); k++) EXPECT_LE(levels[k], levels[k - 1] + 1e-3) << "window " << k;
    // Decay 2 s = -60 dB per 2 s = -30 dB/s; the in-loop damping (Tone) makes the fall a little steeper.
    EXPECT_NEAR(-30.0, test::least_squares_slope(centres, levels), 4.0) << "slope dB/s";
    // Wet peak after the impulse: the input and output gains with the wet headroom keep it near 0.12; limit 0.2.
    EXPECT_LE(test::peak(left, right, 1), .2f);
    EXPECT_EQ(0, test::non_finite(left, right));
}

struct DecayCase {
    float size, decay, expected_db_per_second, tolerance;
};

class ReverbDecayRate : public ::testing::TestWithParam<DecayCase> {};

TEST_P(ReverbDecayRate, FdnEnergyDecayRateSizeAndDecayVariants) {
    const DecayCase& c = GetParam();
    std::vector<float> left, right;
    decay_run(c.size, c.decay, left, right);
    std::vector<double> levels, centres;
    decay_levels(left, right, levels, centres);
    EXPECT_NEAR(c.expected_db_per_second, test::least_squares_slope(centres, levels), c.tolerance) << "slope dB/s";
}

INSTANTIATE_TEST_SUITE_P(Reverb, ReverbDecayRate,
                         ::testing::Values(DecayCase{.5f, .5f, -120.0f, 24.0f},  // Decay 0.5 s: -120 dB/s, ±20 %
                                           DecayCase{0.0f, 2.0f, -30.0f, 4.0f},  // Size 0 (lines at a quarter length)
                                           DecayCase{1.0f, 2.0f, -30.0f, 4.0f}));  // Size 1

TEST(Reverb, FdnFreezeHoldsAndStaysBounded) {
    // Silence runs to 4.5 s: the held tail is checked over 3 s. Freeze is read once per block, so each switch lands on
    // the block that starts at or after its frame.
    constexpr int32_t input_frames = 24000;     // 0.5 s of noise, then silence
    constexpr int32_t freeze_frame = 22000;     // freeze on 2000 frames before the input stops
    constexpr int32_t unfreeze_frame = 216000;  // 4.5 s
    constexpr int32_t frames = 288000;          // 6.0 s
    std::vector<float> noise = test::noise(input_frames, .3f, 12345);
    std::vector<float> left(frames), right(frames);
    run(kRate, frames, 0.0, [&](int32_t n) { return n < input_frames ? noise[n] : 0.0f; },
        [](int32_t n) { return n >= freeze_frame && n < unfreeze_frame ? 1.0f : 0.0f; }, .5f, 2.0f, 0.0f, 1.0f, 1.0f, left,
        right);
    // Energy of each second from 1.5 s: the held tail changes by less than 0.1 dB per second.
    double per_second[] = {test::energy_db(left, right, 72000, kRate), test::energy_db(left, right, 120000, kRate),
                           test::energy_db(left, right, 168000, kRate)};
    for (int32_t k = 1; k < 3; k++) EXPECT_LT(std::fabs(per_second[k] - per_second[k - 1]), .1) << "second " << k;
    EXPECT_EQ(0, test::non_finite(left, right));
    EXPECT_LT(test::peak(left, right, 0), 4.0f);
    // Freeze off at 4.5 s: the tail falls again at the Decay slope, ±20 % of -30 dB/s, measured from 4.7 s (the first
    // 0.2 s drop faster while the loops return to their gains).
    std::vector<double> levels, centres;
    test::window_levels(left, right, 225600, kWindowFrames, 13, kRate, levels, centres);
    EXPECT_NEAR(-30.0, test::least_squares_slope(centres, levels), 6.0) << "slope after unfreeze dB/s";
}

// The Reverb's line delays (0–7) and pre-delay (8) in frames at the end of the last block.
std::vector<float> glide(const test::KernelBus& bus) {
    std::vector<float> result(9);
    for (int32_t i = 0; i < 9; i++) result[i] = bus.state().history[kReverbGlideHistory + i];
    return result;
}

TEST(Reverb, FdnSizeAndPreDelayGlideAndFreezeHolds) {
    // Through the kernel: Size 0 → 1 and Pre-delay 0 → 300 ms in one step. Every line delay and the pre-delay move by at
    // most kReverbGlideMaxSlope frames per frame and arrive at the targets exactly.
    using test::KernelBus;
    auto reverb = [](float size, float pre_delay_ms, float freeze) {
        return std::vector<float>{size, 2.0f, pre_delay_ms, 1.0f, 1.0f, freeze, 0.0f};
    };
    KernelBus bus(EffectKind::Reverb, reverb(0.0f, 0.0f, 0.0f));
    std::vector<float> left(KernelBus::kBlock), right(KernelBus::kBlock);
    bus.process(left.data(), right.data(), 0, KernelBus::kBlock);
    std::vector<float> previous = glide(bus);
    bus.set(reverb(1.0f, 300.0f, 0.0f));
    float limit = kReverbGlideMaxSlope * KernelBus::kBlock + 1e-3f;
    int32_t moving = 0;
    for (int32_t block = 0; block < 200; block++) {  // 1.07 s
        bus.process(left.data(), right.data(), 0, KernelBus::kBlock);
        std::vector<float> now = glide(bus);
        for (size_t i = 0; i < now.size(); i++) {
            EXPECT_LE(std::fabs(now[i] - previous[i]), limit) << "block " << block << " delay " << i;
            if (now[i] != previous[i]) moving = block + 1 > moving ? block + 1 : moving;
        }
        previous = now;
    }
    // The pre-delay is the longest move: 14 400 frames at kReverbGlideMaxSlope × block frames per block.
    EXPECT_EQ(static_cast<int32_t>(std::ceil(300 * .001 * KernelBus::kRate / (kReverbGlideMaxSlope * KernelBus::kBlock))), moving)
        << "blocks of gliding";
    FdnSetup target = fdn_coefficients(1.0f, 2.0f, 300.0f, 1.0f, 1.0f, 0.0f, KernelBus::kRate, 0.0, KernelBus::kBlock, 0.0f);
    std::vector<float> expected{target.delay_a.x, target.delay_a.y, target.delay_a.z, target.delay_a.w, target.delay_b.x,
                                target.delay_b.y, target.delay_b.z, target.delay_b.w, target.pre_delay};
    EXPECT_EQ(expected, previous) << "arrived at the targets";
    // Freeze on, then Size back to 0: the line delays hold while frozen, and glide again once Freeze is off.
    bus.set(reverb(1.0f, 300.0f, 1.0f));
    bus.process(left.data(), right.data(), 0, KernelBus::kBlock);
    bus.set(reverb(0.0f, 300.0f, 1.0f));
    for (int32_t block = 0; block < 10; block++) bus.process(left.data(), right.data(), 0, KernelBus::kBlock);
    EXPECT_EQ(expected, glide(bus)) << "held while frozen";
    bus.set(reverb(0.0f, 300.0f, 0.0f));
    bus.process(left.data(), right.data(), 0, KernelBus::kBlock);
    EXPECT_LT(glide(bus)[7], expected[7]) << "glides after Freeze";
}

TEST(Reverb, FdnMixZeroIsDry) {
    constexpr int32_t frames = 4800;  // 0.1 s of a 440 Hz sine: every frame is checked
    std::vector<float> sine(frames);
    for (int32_t n = 0; n < frames; n++) sine[n] = .5f * static_cast<float>(std::sin(2.0 * test::kTestPi * 440.0 * n / kRate));
    std::vector<float> left(frames), right(frames);
    run(kRate, frames, 0.0, [&](int32_t n) { return sine[n]; }, test::zero_signal, .5f, 2.0f, 0.0f, 1.0f, 0.0f, left, right);
    // Wet gain 0: out = in + 0 × (finite lines), so the output is the input bit for bit.
    int32_t mismatches = 0;
    for (int32_t n = 0; n < frames; n++)
        if (left[n] != sine[n] || right[n] != sine[n]) mismatches++;
    EXPECT_EQ(0, mismatches) << "frames that differ from the input";
}

TEST(Reverb, FdnPreDelayShiftsOnset) {
    constexpr int32_t frames = 8000;  // both first echoes (near frames 1300 and 6100) fall inside
    std::vector<float> dry(frames), dry_right(frames), delayed(frames), delayed_right(frames);
    // The LFO follows the clock, so the clocks are set so both first echoes fall at the same clock time (0.127 s): the
    // no-delay run starts at 0.1 s. With both clocks at 0 the LFO adds about 5 frames to the shift.
    run(kRate, frames, .1, test::impulse_signal, test::zero_signal, .5f, 2.0f, 0.0f, 1.0f, 1.0f, dry, dry_right);
    run(kRate, frames, 0.0, test::impulse_signal, test::zero_signal, .5f, 2.0f, 100.0f, 1.0f, 1.0f, delayed, delayed_right);
    int32_t first = onset(dry, dry_right), second = onset(delayed, delayed_right);
    EXPECT_GE(first, 0) << "no echo without pre-delay";
    EXPECT_GE(second, 0) << "no echo with pre-delay";
    // 100 ms = 4800 frames; ±1 allows for sin rounding in the LFO on another CPU.
    EXPECT_NEAR(4800.0, second - first, 1.0) << "onset shift in frames";
}

// Mix back from 0 under a sustained sine, at eight of its phases: the tank was emptied, and its lines must not repeat the
// sine's hard start. The block edges are left out: the wet gain is no part of this test.
TEST(Reverb, ReturnUnderASineRepeatsNoHardStart) {
    constexpr float amplitude = .3f;
    constexpr size_t block = 96;
    const float own_step = amplitude * static_cast<float>(2.0 * test::kTestPi * 220.0 / kRate);
    const std::vector<float> clip = test::sine_clip(220.0, amplitude);
    float worst = 0.0f;
    for (int32_t phase = 0; phase < 8; phase++) {
        std::unique_ptr<MixerKernel> kernel = test::MasterChain::neutral().build(kRate, block);
        kernel->start(0, test::looping_voice(clip, 0));
        std::vector<float> before, output;
        test::append_render(*kernel, kRate / 10 + phase * 27, before);
        kernel->set_target(test::kernel_id(chain::EngineParameter::ReverbMix), 1.0f);
        test::append_render(*kernel, kRate / 5, output);
        EXPECT_GT(test::max_step(output, kRate / 10), own_step * 1.05f) << "the tail sounds";
        for (size_t n = block; n + block < output.size() / 2; n++)
            if (n % block > 1 && n % block < block - 1)
                worst = std::fmax(worst, std::fmax(test::jump_at(output, n, 0), test::jump_at(output, n, 1)));
    }
    // A line's first repeat may start at the sine's slope: half of that change of slope shows as a jump.
    EXPECT_LE(worst, .5f * own_step * kReverbInputGain * kReverbOutputGain);
}

// The jumps the moving reads of the lines leave in the tail of a sine at .3 (.00007 measured on the host, 2026-12-28).
constexpr float kReadNoise = 2e-4f;

// Mix moved under a sustained sine, off and on included.
TEST(Reverb, MixMovesWithoutAStepAtABlockEdge) {
    for (int32_t block : {96, 128, 8192}) {
        const test::GainMove move = test::move_gain(test::MasterChain::neutral(), chain::EngineParameter::ReverbMix, 220.0, .3f, block);
        EXPECT_GT(move.wet_peak, .03f) << "the tail sounds";
        EXPECT_LE(move.jump_excess, kReadNoise) << "block " << block;
        EXPECT_LE(move.drag_excess, kReadNoise) << "drag, block " << block;
    }
}

// Shimmer moved in a sounding tail.
TEST(Reverb, ShimmerMovesWithoutAStepAtABlockEdge) {
    test::MasterChain chain = test::MasterChain::neutral();
    chain.set(chain::EngineParameter::ReverbMix, 1.0f);
    chain.set(chain::EngineParameter::ReverbTone, 0.0f);
    for (int32_t block : {96, 128}) {
        const test::GainMove move = test::move_gain(chain, chain::EngineParameter::ShimmerAmount, 220.0, .3f, block);
        EXPECT_GT(move.wet_peak, .03f) << "the Shimmer sounds";
        EXPECT_LE(move.jump_excess, kReadNoise) << "block " << block;
        EXPECT_LE(move.drag_excess, kReadNoise) << "drag, block " << block;
    }
}

class ReverbReads : public ::testing::TestWithParam<int32_t> {};

TEST_P(ReverbReads, FdnReadsStayInRange) {
    // 1.5 laps of the ring: the write counter wraps and the reads wrap with it. A read outside the memory fails under
    // AddressSanitizer, so finishing the run is the check; the outputs must stay finite.
    int32_t rate = GetParam();
    int32_t frames = fdn_pre_frames(rate) * 3 / 2;
    std::vector<float> noise = test::noise(frames, .5f, 12345);
    std::vector<float> left(frames), right(frames);
    for (float size : {0.0f, 1.0f}) {
        for (float pre_delay : {0.0f, 300.0f}) {
            run(rate, frames, 0.0, [&](int32_t n) { return noise[n]; }, test::zero_signal, size, 2.0f, pre_delay, 1.0f, 1.0f,
                left, right);
            EXPECT_EQ(0, test::non_finite(left, right)) << "rate " << rate << " size " << size << " pre-delay " << pre_delay;
        }
    }
}

INSTANTIATE_TEST_SUITE_P(Reverb, ReverbReads, ::testing::Values(44100, 48000, 96000));

}  // namespace
}  // namespace zenezing
