#include <gtest/gtest.h>

#include <cmath>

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
    for (float setting : {1.0f, 2.0f}) {
        float ceiling = db_to_gain(-kLimiterStepDb * setting), gain = 1.0f;
        // Below the ceiling: no gain change at all.
        for (int32_t i = 0; i < 1000; i++) {
            gain = ride_gain(gain, ceiling * .99f, ceiling, release);
            ASSERT_EQ(1.0f, gain);
        }
        // A peak above it: the output is at or below the ceiling at once (zero lookahead, instant attack) …
        for (float level : {ceiling * 1.01f, .9f, 1.5f, 4.0f}) {
            gain = ride_gain(gain, level, ceiling, release);
            EXPECT_LE(level * gain, ceiling * 1.000001f) << "setting " << setting << " level " << level;
        }
        // … then the gain rises back toward 1 within a few release times, never above it.
        for (int32_t i = 0; i < kRate * kLimiterReleaseSeconds * 10; i++) gain = ride_gain(gain, 0.0f, ceiling, release);
        EXPECT_GT(gain, .99f);
        EXPECT_LE(gain, 1.0f);
    }
}

}  // namespace
}  // namespace zenezing
