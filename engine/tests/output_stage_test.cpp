#include <gtest/gtest.h>

#include <algorithm>
#include <cmath>
#include <utility>
#include <vector>

#include "dsp/equalizer.h"
#include "dsp/output_stage.h"
#include "test_signals.h"

namespace zenezing {
namespace {

constexpr int32_t kRate = 48000;

double db(const Biquad& filter, double hz) { return test::biquad_db(filter, hz, kRate); }

// The lift the Output EQ default replaces: an RBJ peaking filter at 8 kHz, 4 octaves wide, linear gain 2, in dB at `hz`.
double old_lift_db(double hz) {
    double w0 = 2.0 * test::kTestPi * 8000.0 / kRate, sine = std::sin(w0), cosine = std::cos(w0), amplitude = std::sqrt(2.0);
    double alpha = sine * std::sinh(std::log(2.0) / 2.0 * 4.0 * w0 / sine);
    double a0 = 1.0 + alpha / amplitude;
    Biquad old;
    old.b0 = static_cast<float>((1.0 + alpha * amplitude) / a0);
    old.b1 = static_cast<float>(-2.0 * cosine / a0);
    old.b2 = static_cast<float>((1.0 - alpha * amplitude) / a0);
    old.a1 = static_cast<float>(-2.0 * cosine / a0);
    old.a2 = static_cast<float>((1.0 - alpha / amplitude) / a0);
    return db(old, hz);
}

TEST(OutputStage, EqZeroDbIsFlat) {
    // At 0 dB every band is exactly unity (b = a), so skipping it changes nothing; away from 0 the band moves its region.
    for (int32_t band = 0; band < kEqBands; band++) {
        Biquad flat = eq_band(band, 0.0f, kRate);
        EXPECT_NEAR(flat.a1, flat.b1, 1e-6f) << "band " << band;
        EXPECT_NEAR(flat.a2, flat.b2, 1e-6f) << "band " << band;
        EXPECT_NEAR(1.0f, flat.b0, 1e-6f) << "band " << band;
        for (float hz : {50.0f, 1000.0f, 10000.0f}) EXPECT_NEAR(0.0, db(flat, hz), 1e-4) << "band " << band << " " << hz << " Hz";
    }
    EXPECT_NEAR(12.0, db(eq_band(0, 12.0f, kRate), 20.0), .3) << "Bass shelf reaches its gain at the low end";
    EXPECT_NEAR(0.0, db(eq_band(0, 12.0f, kRate), 10000.0), .3) << "Bass leaves the highs";
    EXPECT_NEAR(-12.0, db(eq_band(1, -12.0f, kRate), kEqMidHz), 1e-3) << "Mid peak at its centre";
    EXPECT_NEAR(12.0, db(eq_band(2, 12.0f, kRate), 20000.0), .3) << "Treble shelf reaches its gain at the top";
    EXPECT_NEAR(0.0, db(eq_band(2, 12.0f, kRate), 50.0), .3) << "Treble leaves the lows";
}

TEST(OutputStage, EqOutputDefaultMatchesOldLift) {
    // The Output EQ's default (Treble +6 dB) stands in for the old +6 dB peak at 8 kHz, 4 octaves wide.
    Biquad treble = eq_band(2, 6.0f, kRate);
    double sum = 0.0;
    int32_t count = 0;
    for (double hz = 100.0; hz <= 16000.0; hz *= 1.02, count++) {
        double error = db(treble, static_cast<float>(hz)) - old_lift_db(static_cast<float>(hz));
        sum += error * error;
    }
    EXPECT_LT(std::sqrt(sum / count), 1.0) << "RMS difference in dB";
}

TEST(OutputStage, LowCutHighPassAt150Hz) {
    Biquad low_cut = biquad_highpass(kLowCutHz, kRate);
    EXPECT_NEAR(-3.0, db(low_cut, kLowCutHz), .05) << "Butterworth corner";
    EXPECT_NEAR(-24.0, db(low_cut, kLowCutHz / 4), 1.0) << "12 dB per octave below the corner";
    EXPECT_NEAR(0.0, db(low_cut, 2000.0), .05) << "the pads' range passes";
}

TEST(OutputStage, LowCutSwitchRampsPerFrame) {
    // The kernel smooths the switch once per block (0 → 0.41 → 0.66 … at 128 frames); per frame the mix moves by at most
    // one block's step / frames, also across the block boundary, and ends each block on that block's value.
    constexpr int32_t frames = 128;
    float interpolation = 1.0f - static_cast<float>(std::exp(-frames / (kRate * .005))), target = 1.0f, value = 0.0f,
          last = 0.0f;
    for (int32_t block = 0; block < 8; block++) {
        float next = value + (target - value) * interpolation, step = std::fabs(next - value) / frames;
        for (int32_t frame = 0; frame < frames; frame++) {
            float mix = low_cut_mix_at(value, next, frame, frames);
            EXPECT_LE(std::fabs(mix - last), step + 1e-6f) << "block " << block << " frame " << frame;
            last = mix;
        }
        EXPECT_NEAR(next, last, 1e-6f) << "block " << block << " ends on its value";
        value = next;
    }
}

TEST(OutputStage, LimiterRidesPeaksDownToTheCeiling) {
    float release = static_cast<float>(std::exp(-1.0 / (kRate * kLimiterReleaseSeconds)));
    for (float depth_db : {1.0f, 3.0f, 6.0f}) {
        float ceiling = db_to_gain(-depth_db), gain = 1.0f;
        // Below the ceiling: no gain change at all.
        for (int32_t i = 0; i < 1000; i++) {
            gain = ride_gain(gain, ceiling * .99f, ceiling, release);
            ASSERT_EQ(1.0f, gain);
        }
        // A held peak above it: the output is at or below the ceiling at once (zero lookahead, instant attack) …
        for (float level : {ceiling * 1.01f, .9f, 1.5f, 4.0f}) {
            gain = ride_gain(gain, level, ceiling, release);
            EXPECT_LE(level * gain, ceiling * 1.000001f) << "depth " << depth_db << " level " << level;
        }
        // … then the gain rises back toward 1 within a few release times, never above it.
        for (int32_t i = 0; i < kRate * kLimiterReleaseSeconds * 10; i++) gain = ride_gain(gain, 0.0f, ceiling, release);
        EXPECT_GT(gain, .99f);
        EXPECT_LE(gain, 1.0f);
    }
}

// A tone above the ceiling that lasts: once the gain is down it stands still from peak to peak. A gain that climbs back
// between two peaks cuts the next one flat, which is heard as hiss. The louder channel sets the gain of both, and the
// blocks' sizes change nothing.
TEST(OutputStage, LimiterGainStandsStillUnderALastingTone) {
    for (int32_t rate : {44100, 48000}) {
        for (double hz : {40.0, 110.0}) {
            RidingLimiterStage stage;
            stage.configure(rate);
            std::vector<float> input(static_cast<size_t>(rate) * 2);
            for (int32_t n = 0; n < rate; n++) {
                input[n * 2 + 1] = static_cast<float>(2.0 * std::sin(2.0 * test::kTestPi * hz * n / rate));
                input[n * 2] = input[n * 2 + 1] / 2.0f;
            }
            std::vector<float> output = input;
            for (int32_t at = 0, block = 1, frames; at < rate; at += frames, block = block * 3 % 257) {
                frames = std::min(block, rate - at);
                stage.process(output.data() + at * 2, frames, 2, 6.0f);
            }
            float low = 1.0f, high = 0.0f;
            for (int32_t n = rate / 10; n < rate; n++) {
                if (std::fabs(input[n * 2]) < .1f) continue;
                float gain = output[n * 2] / input[n * 2];
                low = std::fmin(low, gain);
                high = std::fmax(high, gain);
            }
            EXPECT_NEAR(db_to_gain(-6.0f) / 2.0f, low, 1e-4f) << rate << " Hz, tone " << hz;
            EXPECT_LT(high - low, 1e-3f) << rate << " Hz, tone " << hz;
        }
    }
}

// One short peak, then a sound that needs less reduction: the gain waits for the hold time, then returns to what that sound
// needs, never past it, so no later peak is cut.
TEST(OutputStage, LimiterReturnsToWhatTheSoundAfterAPeakNeeds) {
    constexpr float peak = 4.0f;
    const float ceiling = db_to_gain(-6.0f);
    const int32_t hold = static_cast<int32_t>(kRate * kLimiterHoldSeconds);
    const int32_t release = static_cast<int32_t>(kRate * kLimiterReleaseSeconds);
    for (float after : {.3f, 1.0f}) {
        const float needed = std::fmin(1.0f, ceiling / after);
        RidingLimiterStage stage;
        stage.configure(kRate);
        std::vector<float> block(static_cast<size_t>(kRate) * 2, after);
        block[0] = block[1] = peak;
        stage.process(block.data(), kRate, 2, 6.0f);
        for (int32_t n = 1; n < hold; n++) ASSERT_NEAR(ceiling / peak, block[n * 2] / after, 1e-6f) << "held, frame " << n;
        for (int32_t n = hold; n < kRate; n++) ASSERT_LE(block[n * 2] / after, needed * 1.000001f) << "frame " << n;
        // A peak on the first frame gets the longest hold. One release time later 1/e of the way is left: a gain that heads
        // for 1 and stops at what the sound needs would be there already.
        EXPECT_NEAR(std::exp(-1.0f), (needed - block[(hold * 5 / 4 + release) * 2] / after) / (needed - ceiling / peak), .01f)
            << "after " << after;
        EXPECT_NEAR(needed, block[(kRate - 1) * 2] / after, 1e-3f) << "after " << after;
    }
}

TEST(OutputStage, PeakHoldSpansItsTimeAndKeepsALaterLowerPeak) {
    for (int32_t rate : {44100, 48000}) {
        PeakHold hold;
        hold.configure(rate, kLimiterHoldSeconds);
        const int32_t span = static_cast<int32_t>(std::ceil(static_cast<float>(rate) * kLimiterHoldSeconds));
        for (int32_t start = 0; start <= span / 4; start++) {  // every place in a part the peak can fall
            hold.clear();
            for (int32_t n = 0; n < start; n++) ASSERT_EQ(0.0f, hold.next(0.0f));
            int32_t high = 0, low = 0;
            for (int32_t n = 0; n < span * 3; n++) {
                float held = hold.next(n == 0 ? 1.0f : n == span / 2 ? .5f : 0.0f);
                if (held == 1.0f) high++;
                if (held == .5f) low++;
            }
            EXPECT_GE(high, span) << rate << " Hz, start " << start;
            EXPECT_LE(high, span * 5 / 4 + 5) << rate << " Hz, start " << start;
            EXPECT_GE(high + low, span / 2 + span) << "the lower peak keeps its own time, " << rate << " Hz, start " << start;
        }
    }
}

// The Limiter switched off and on again, or the stream opened again: a peak from before does not turn the new sound down.
TEST(OutputStage, LimiterForgetsOldPeaksWhileOffAndOnReopen) {
    for (bool reopen : {false, true}) {
        RidingLimiterStage stage;
        stage.configure(kRate);
        std::vector<float> loud(static_cast<size_t>(kRate) * 2, 2.0f);
        stage.process(loud.data(), kRate, 2, 6.0f);
        if (reopen)
            stage.configure(kRate);
        else
            stage.process(loud.data(), kRate, 2, 0.0f);
        std::vector<float> quiet(256, .25f);
        stage.process(quiet.data(), 128, 2, 6.0f);
        for (float sample : quiet) ASSERT_EQ(.25f, sample) << (reopen ? "reopened" : "off and on");
    }
}

// A value beyond the deepest step or below Off counts as that end.
TEST(OutputStage, LimiterDepthIsBounded) {
    for (float level : {.4f, .9f}) {
        for (auto [asked, taken] : {std::pair{1e9f, kLimiterMaxDepthDb}, std::pair{-1e9f, 0.0f}}) {
            std::vector<float> beyond(256, level), bound(256, level);
            RidingLimiterStage a, b;
            a.configure(kRate);
            b.configure(kRate);
            a.process(beyond.data(), 128, 2, asked);
            b.process(bound.data(), 128, 2, taken);
            EXPECT_EQ(bound, beyond) << "depth " << asked << " level " << level;
        }
    }
}

// The last cut: up to 0 dBFS bit for bit (the sign of a zero too), above it 0 dBFS on the sample's side.
TEST(OutputStage, CutAtFullScaleLeavesEverythingUpToItAlone) {
    const std::vector<float> input = {0.0f, -0.0f, .5011873f, -.8912511f, std::nextafter(1.0f, 0.0f), 1.0f, -1.0f,
                                      std::nextafter(1.0f, 2.0f), -1.5f, 1e6f, -INFINITY, INFINITY};
    std::vector<float> samples = input;
    cut_at_full_scale(samples.data(), static_cast<int32_t>(samples.size()), 1);
    for (size_t i = 0; i < input.size(); i++) {
        const float expected = std::fabs(input[i]) <= 1.0f ? input[i] : std::copysign(1.0f, input[i]);
        EXPECT_EQ(expected, samples[i]) << "x=" << input[i];
        EXPECT_EQ(std::signbit(expected), std::signbit(samples[i])) << "x=" << input[i];
    }
}

}  // namespace
}  // namespace zenezing
