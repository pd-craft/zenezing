#include <gtest/gtest.h>

#include <cmath>
#include <vector>

#include "dsp/reverb.h"
#include "fdn_loop.h"
#include "test_signals.h"

namespace zenezing {
namespace {

using test::FdnLoop;
constexpr int32_t kRate = 48000;
constexpr int32_t kBlock = FdnLoop::kBlock;
constexpr int32_t kWindowFrames = 4800;  // 0.1 s

FdnLoop::Signal constant(float value) {
    return [value](int32_t) { return value; };
}

int32_t mismatches(const std::vector<float>& x, const std::vector<float>& y, int32_t from, int32_t to) {
    int32_t count = 0;
    for (int32_t n = from; n < to; n++)
        if (x[n] != y[n]) count++;
    return count;
}

double db(double ratio) { return 10.0 * std::log10(ratio); }

// The tail 0.35–1.35 s of left + right at Shimmer `amount` (Size .5, Decay 4, Pre-delay 0, Tone 1, Mix 1),
// Hann-windowed (symmetric), one second of samples.
std::vector<double> tail(const FdnLoop::Signal& input, float amount) {
    constexpr int32_t frames = 64800;  // 1.35 s: the tail ends here
    constexpr int32_t start = 16800;   // 0.35 s
    std::vector<float> left(frames), right(frames);
    FdnLoop loop(kRate);
    loop.run(0, frames, input, test::zero_signal, constant(amount), .5f, 4.0f, 0.0f, 1.0f, 1.0f, left, right);
    std::vector<double> result(kRate);
    for (int32_t n = 0; n < kRate; n++) {
        double window = .5 - .5 * std::cos(2.0 * test::kTestPi * n / (kRate - 1));
        result[n] = (static_cast<double>(left[start + n]) + right[start + n]) * window;
    }
    return result;
}

// Power of the DFT bins inside 3 % of `centre` (integer Hz, a 1 s window), by Goertzel's recurrence per bin.
double band_power(const std::vector<double>& x, int32_t centre) {
    int32_t first = static_cast<int32_t>(std::floor(.97 * centre)) + 1, last = static_cast<int32_t>(std::ceil(1.03 * centre)) - 1;
    double sum = 0.0;
    for (int32_t k = first; k <= last; k++) {
        double coefficient = 2.0 * std::cos(2.0 * test::kTestPi * k / static_cast<double>(x.size()));
        double s1 = 0.0, s2 = 0.0;
        for (double value : x) {
            double s0 = value + coefficient * s1 - s2;
            s2 = s1;
            s1 = s0;
        }
        sum += s1 * s1 + s2 * s2 - coefficient * s1 * s2;
    }
    return sum;
}

// Energy of the one-sided spectrum (bins 0 to N/2): half the full Parseval sum plus the DC and Nyquist bins.
double one_sided_energy(const std::vector<double>& x) {
    double energy = 0.0, dc = 0.0, nyquist = 0.0;
    for (size_t n = 0; n < x.size(); n++) {
        energy += x[n] * x[n];
        dc += x[n];
        nyquist += n % 2 == 0 ? x[n] : -x[n];
    }
    return .5 * (static_cast<double>(x.size()) * energy + dc * dc + nyquist * nyquist);
}

// Energy in dB of the wet part (output minus the dry input, which Mix 1 adds undelayed).
double wet_energy_db(const std::vector<float>& left, const std::vector<float>& right, const std::vector<float>& input,
                     int32_t start, int32_t length) {
    double sum = 0.0;
    for (int32_t n = start; n < start + length; n++) {
        double l = left[n] - static_cast<double>(input[n]), r = right[n] - static_cast<double>(input[n]);
        sum += l * l + r * r;
    }
    return 10.0 * std::log10(sum);
}

TEST(Shimmer, ZeroAmountIsReverbOnly) {
    // Size .5, Decay 2, Pre-delay 0, Tone 1, Mix 1, no freeze, seeded noise. Shimmer 0.5 is on for the blocks that start
    // before 10 000 frames, so the first block with it off starts at 10 240 (block 40).
    constexpr int32_t frames = 15360;
    constexpr int32_t switch_frame = 10240;
    std::vector<float> noise = test::noise(frames, .3f, 12345);
    FdnLoop::Signal input = [&](int32_t n) { return noise[n]; };
    std::vector<float> a_left(frames), a_right(frames), b_left(frames), b_right(frames), c_left(frames), c_right(frames),
        d_left(frames), d_right(frames);
    // Run A: Shimmer 0. Run B: a negative amount, which saturates to 0: the same skip.
    FdnLoop a(kRate);
    a.run(0, frames, input, test::zero_signal, test::zero_signal, .5f, 2.0f, 0.0f, 1.0f, 1.0f, a_left, a_right);
    FdnLoop b(kRate);
    b.run(0, frames, input, test::zero_signal, constant(-1.0f), .5f, 2.0f, 0.0f, 1.0f, 1.0f, b_left, b_right);
    // Run C: Shimmer on until the switch, then 0. Run D: C's state at the switch, continued with the negative amount.
    FdnLoop c(kRate);
    c.run(0, switch_frame, input, test::zero_signal, [](int32_t n) { return n < 10000 ? .5f : 0.0f; }, .5f, 2.0f, 0.0f, 1.0f,
          1.0f, c_left, c_right);
    FdnLoop d = c;
    c.run(switch_frame, frames, input, test::zero_signal, test::zero_signal, .5f, 2.0f, 0.0f, 1.0f, 1.0f, c_left, c_right);
    d.run(switch_frame, frames, input, test::zero_signal, constant(-1.0f), .5f, 2.0f, 0.0f, 1.0f, 1.0f, d_left, d_right);
    // Shimmer 0 skips the shifter block, so the arithmetic is the plain Reverb's: no sample may differ.
    EXPECT_EQ(0, mismatches(a_left, b_left, 0, frames) + mismatches(a_right, b_right, 0, frames)) << "A and B";
    EXPECT_EQ(0, mismatches(c_left, d_left, switch_frame, frames) + mismatches(c_right, d_right, switch_frame, frames))
        << "C and D after the switch";
    // Not vacuous: with Shimmer 0.5 the output differs from the Reverb-only run before the switch.
    EXPECT_GT(mismatches(c_left, a_left, 0, switch_frame) + mismatches(c_right, a_right, 0, switch_frame), 0)
        << "Shimmer 0.5 changes the output";
}

TEST(Shimmer, DelayFallsOneFramePerFrame) {
    FdnSetup setup = fdn_coefficients(.5f, 2.0f, 0.0f, 1.0f, 1.0f, 0.0f, kRate, 0.0, kBlock, 1.0f);
    float window = setup.shimmer_window, step = setup.shimmer_step;
    // 60 ms at 48 kHz = 2880 frames, exact in float. The step is (2^(12/12) − 1) / 2880, rounded to float once.
    EXPECT_NEAR(kShimmerWindowMs * 48.0f, window, 1e-3f) << "window frames";
    EXPECT_NEAR(1.0 / 2880.0, step, 1e-6 * (1.0 / 2880.0)) << "phase step";
    // The phase is accumulated per frame, as in the kernel: one sweep is 2880 steps. The two rounded delays near 2883
    // frames (ULP 2.4e-4) and the rounded phase bound the difference by about 8e-4 frames.
    float phase = 0.0f;
    int32_t steps = 0;
    while (phase + step <= 1.0f) {
        float next = phase + step;
        EXPECT_NEAR(1.0, shimmer_delay(phase, window) - shimmer_delay(next, window), 1e-3) << "phase " << phase;
        phase = next;
        steps++;
    }
    EXPECT_EQ(2880, steps) << "one sweep";
    // Both end points are exact in float.
    EXPECT_EQ(2883.0f, shimmer_delay(0.0f, window)) << "delay at phase 0 = window + margin";
    EXPECT_EQ(static_cast<float>(kHermiteMinDelayFrames), shimmer_delay(1.0f, window)) << "delay at phase 1 = margin";
}

TEST(Shimmer, WeightCrossfadeSumsToOne) {
    // The two taps' weights are smoothstep(t) and smoothstep(1 − t), t the triangle of the phase, so they sum to 1.
    for (int32_t k = 0; k <= 2880; k++) {
        float phase = k / 2880.0f;
        float other = phase >= .5f ? phase - .5f : phase + .5f;
        float weight = shimmer_weight(phase);
        EXPECT_NEAR(1.0, weight + shimmer_weight(other), 1e-6) << "sum at " << k;
        EXPECT_NEAR(weight, shimmer_weight(1.0f - phase), 1e-6f) << "mirror at " << k;
    }
    EXPECT_NEAR(0.0f, shimmer_weight(0.0f), 1e-6f) << "weight at the jump";
    EXPECT_NEAR(1.0f, shimmer_weight(.5f), 1e-6f) << "weight halfway";
}

TEST(Shimmer, ShiftsUpAnOctave) {
    // 440 Hz at amplitude 0.3 for 0.3 s, then silence. The tail 0.35–1.35 s is one second: its integer-Hz bins are 1 Hz
    // apart, and a band is the bins within 3 % of its centre.
    FdnLoop::Signal sine = [](int32_t n) {
        return n < 14400 ? .3f * static_cast<float>(std::sin(2.0 * test::kTestPi * 440.0 * n / kRate)) : 0.0f;
    };
    std::vector<double> tail_off = tail(sine, 0.0f), tail_mid = tail(sine, .3f), tail_full = tail(sine, 1.0f);
    EXPECT_LT(db(band_power(tail_off, 880) / band_power(tail_off, 440)), -50.0) << "880 Hz relative to 440 Hz without Shimmer";
    EXPECT_GT(db(band_power(tail_mid, 880) / band_power(tail_mid, 440)), -13.0) << "880 Hz relative to 440 Hz at Amount 0.3";
    // Amount 1: the cascade climbs; 1760 Hz holds a large share of the one-sided tail energy.
    EXPECT_GT(db(band_power(tail_full, 1760) / one_sided_energy(tail_full)), -12.0) << "1760 Hz share at Amount 1";
}

class ShimmerTail : public ::testing::TestWithParam<float> {};

TEST_P(ShimmerTail, TailStillDecays) {
    // Impulse, Decay 2, Tone 1, Mix 1, Pre-delay 0, Shimmer 1; 17 windows of 0.1 s from 0.3 s.
    float size = GetParam();
    constexpr int32_t frames = 96000;
    std::vector<float> left(frames), right(frames);
    FdnLoop loop(kRate);
    loop.run(0, frames, test::impulse_signal, test::zero_signal, constant(1.0f), size, 2.0f, 0.0f, 1.0f, 1.0f, left, right);
    std::vector<double> levels, centres;
    test::window_levels(left, right, 14400, kWindowFrames, 17, kRate, levels, centres);
    for (size_t k = 1; k < levels.size(); k++) EXPECT_LE(levels[k], levels[k - 1] + 1e-3) << "window " << k;
    // Decay 2 s is -30 dB/s; the bounds are that rate and twice it (the damping and the octave path steepen the fall).
    double slope = test::least_squares_slope(centres, levels);
    EXPECT_GE(slope, -60.0) << "slope dB/s";
    EXPECT_LE(slope, -30.0) << "slope dB/s";
    EXPECT_LE(test::peak(left, right, 1), .15f) << "wet peak after the impulse";
    EXPECT_EQ(0, test::non_finite(left, right));
}

INSTANTIATE_TEST_SUITE_P(Shimmer, ShimmerTail, ::testing::Values(0.0f, .5f, 1.0f));

TEST(Shimmer, FreezeHoldsAndStaysBounded) {
    // Freeze from 22 000 to 168 000 frames, Shimmer 1.
    constexpr int32_t input_frames = 24000;     // 0.5 s of noise, then silence
    constexpr int32_t freeze_frame = 22000;     // freeze on before the input stops
    constexpr int32_t unfreeze_frame = 168000;  // 3.5 s
    constexpr int32_t frames = 216000;          // 4.5 s
    std::vector<float> noise = test::noise(input_frames, .3f, 12345);
    std::vector<float> left(frames), right(frames);
    FdnLoop loop(kRate);
    loop.run(0, frames, [&](int32_t n) { return n < input_frames ? noise[n] : 0.0f; },
             [](int32_t n) { return n >= freeze_frame && n < unfreeze_frame ? 1.0f : 0.0f; }, constant(1.0f), .5f, 2.0f, 0.0f,
             1.0f, 1.0f, left, right);
    // Two frozen seconds (1.5–2.5 s, 2.5–3.5 s): kReverbFreezeGain loses 0.005 % per trip, so 0.05 dB admits float
    // noise and a slow leak.
    EXPECT_LT(std::fabs(test::energy_db(left, right, 72000, kRate) - test::energy_db(left, right, 120000, kRate)), .05)
        << "change between frozen seconds";
    EXPECT_EQ(0, test::non_finite(left, right));
    EXPECT_LT(test::peak(left, right, 0), 1.0f);
    // Freeze off at 3.5 s: the tail falls again, measured from 3.7 s.
    std::vector<double> levels, centres;
    test::window_levels(left, right, 177600, kWindowFrames, 8, kRate, levels, centres);
    double slope = test::least_squares_slope(centres, levels);
    EXPECT_GE(slope, -60.0) << "slope after unfreeze dB/s";
    EXPECT_LE(slope, -30.0) << "slope after unfreeze dB/s";
}

TEST(Shimmer, LongDecayStaysBounded) {
    // Decay 30 s, Size 1, Tone 1, Mix 1, Shimmer 1, Pre-delay 0. Noise of amplitude 1 for 4 s, then 1 s of silence, at
    // 22 050 Hz.
    constexpr int32_t rate = 22050;
    constexpr int32_t fed_frames = 4 * rate;
    constexpr int32_t frames = 5 * rate;
    std::vector<float> input = test::noise(fed_frames, 1.0f, 12345);
    input.resize(frames, 0.0f);
    std::vector<float> left(frames), right(frames);
    FdnLoop loop(rate);
    loop.run(0, frames, [&](int32_t n) { return input[n]; }, test::zero_signal, constant(1.0f), 1.0f, 30.0f, 0.0f, 1.0f, 1.0f,
             left, right);
    double seconds[5];
    for (int32_t s = 0; s < 5; s++) seconds[s] = wet_energy_db(left, right, input, s * rate, rate);
    EXPECT_EQ(0, test::non_finite(left, right));
    EXPECT_LT(test::peak(left, right, 0), 3.0f);  // the dry input is at most 1
    // Fed: the third second is at most 0.5 dB above the second; the bound only has to exclude runaway growth.
    EXPECT_LE(seconds[3] - seconds[2], .5) << "build-up while fed";
    // Input stopped: the first silent second falls.
    EXPECT_LT(seconds[4] - seconds[3], -1.0) << "fall after the input stops";
}

class ShimmerReads : public ::testing::TestWithParam<int32_t> {};

TEST_P(ShimmerReads, ReadsStayInRange) {
    // 1.2 laps of the pre-delay ring at Shimmer 1: the write counter wraps once and the reads wrap with it. A read
    // outside the memory fails under AddressSanitizer, so finishing the run is the check.
    int32_t rate = GetParam();
    int32_t frames = fdn_pre_frames(rate) * 6 / 5;
    std::vector<float> noise = test::noise(frames, .5f, 12345);
    std::vector<float> left(frames), right(frames);
    for (float size : {0.0f, 1.0f}) {
        for (float pre_delay : {0.0f, 300.0f}) {
            FdnLoop loop(rate);
            loop.run(0, frames, [&](int32_t n) { return noise[n]; }, test::zero_signal, constant(1.0f), size, 2.0f, pre_delay,
                     1.0f, 1.0f, left, right);
            EXPECT_EQ(0, test::non_finite(left, right)) << "rate " << rate << " size " << size << " pre-delay " << pre_delay;
        }
    }
}

INSTANTIATE_TEST_SUITE_P(Shimmer, ShimmerReads, ::testing::Values(44100, 48000, 96000));

class ShimmerGain : public ::testing::TestWithParam<float> {};

TEST_P(ShimmerGain, GainMatchesTapDelay) {
    // The shifted path decays at the loop gain of the taps' mean delay, (margin + window / 2) frames.
    float decay = GetParam();
    FdnSetup setup = fdn_coefficients(1.0f, decay, 0.0f, 1.0f, 1.0f, 0.0f, kRate, 0.0, kBlock, 1.0f);
    float mean_delay_seconds = (kHermiteMinDelayFrames + setup.shimmer_window * .5f) / kRate;
    EXPECT_NEAR(reverb_line_gain(mean_delay_seconds, decay), setup.shimmer_gain, 1e-6f) << "gain at the mean tap delay";
    EXPECT_LE(setup.shimmer_gain, kReverbFreezeGain) << "never above the Freeze gain";
    // Line 4 at Size 1 is 82.7 ms (3970 frames): the shorter path keeps more of its level.
    EXPECT_GT(setup.shimmer_gain, setup.gain_b.x) << "shorter than line 4";
}

INSTANTIATE_TEST_SUITE_P(Shimmer, ShimmerGain, ::testing::Values(.2f, 2.0f, 30.0f));

}  // namespace
}  // namespace zenezing
