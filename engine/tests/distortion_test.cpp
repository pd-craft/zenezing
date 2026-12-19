#include <gtest/gtest.h>

#include <cmath>

#include "dsp/distortion.h"
#include "test_signals.h"

namespace zenezing {
namespace {

constexpr int32_t kRate = 48000;
constexpr double kSineHz = 200.0;  // 240 frames per cycle: one second holds whole cycles

double db(double ratio) { return 20.0 * std::log10(ratio); }

// RMS of one second of the reference sine through distort (Tone open, Mix 1); drive 0 = dry, as the kernel skips the effect.
double rms(float drive, bool trimmed) {
    EffectState state;
    DistortionSetup setup = distortion_coefficients(drive, 1.0f, 1.0f, trimmed ? distortion_trim(drive) : 1.0f, kRate);
    double sum = 0.0;
    for (int32_t n = 0; n < kRate; n++) {
        float x = kDistortionTrimLevel * static_cast<float>(std::sin(2.0 * test::kTestPi * kSineHz * n / kRate));
        float y = drive > 0.0f ? distort(state, setup, x, 0) : x;
        sum += static_cast<double>(y) * y;
    }
    return std::sqrt(sum / kRate);
}

TEST(Distortion, AutoTrimLevelWithin1dB) {
    // One second of a sine at the trim's reference level. Drive 0 = the effect is off (skipped): the dry signal.
    double dry = rms(0.0f, true);
    for (float drive : {.01f, .1f, .25f, .5f, .75f, 1.0f}) {
        double level = db(rms(drive, true) / dry);
        EXPECT_LT(std::fabs(level), 1.0) << "drive=" << drive << ": " << level << " dB";
    }
    // Can fail: without the trim, Drive 1 is far louder than dry.
    EXPECT_GT(db(rms(1.0f, false) / dry), 6.0);
}

TEST(Distortion, TrimUnityAtRestAndFallingWithDrive) {
    EXPECT_EQ(1.0f, distortion_gain(0.0f));
    EXPECT_EQ(1.0f + kDistortionMaxDrive, distortion_gain(1.0f));
    EXPECT_EQ(1.0f, distortion_gain(-1.0f));
    EXPECT_EQ(1.0f + kDistortionMaxDrive, distortion_gain(2.0f));
    // Drive 0: tanh barely bends the reference sine, so the trim is within 0.2 dB of 1 (no level step when Drive leaves 0).
    float rest = distortion_trim(0.0f);
    EXPECT_GE(rest, 1.0f);
    EXPECT_LT(db(rest), .2);
    float previous = rest;
    for (int32_t i = 1; i <= 100; i++) {
        float trim = distortion_trim(i / 100.0f);
        EXPECT_LT(trim, previous) << "drive=" << i / 100.0f;
        EXPECT_GT(trim, 0.0f) << "drive=" << i / 100.0f;
        previous = trim;
    }
}

TEST(Distortion, ToneOpenSkipsFilterDarkerBelow) {
    for (int32_t rate : {44100, 48000}) {
        EXPECT_EQ(1.0f, distortion_tone_coefficient(1.0f, rate));
        EXPECT_EQ(1.0f, distortion_tone_coefficient(2.0f, rate));
        EXPECT_NEAR(one_pole(kDistortionToneDarkHz, static_cast<float>(rate)), distortion_tone_coefficient(0.0f, rate), 1e-6f);
        EXPECT_EQ(distortion_tone_coefficient(0.0f, rate), distortion_tone_coefficient(-1.0f, rate));
        float previous = 0.0f;
        for (int32_t i = 0; i < 100; i++) {
            float coefficient = distortion_tone_coefficient(i / 100.0f, rate);
            EXPECT_GT(coefficient, previous) << "tone=" << i / 100.0f;
            EXPECT_LT(coefficient, 1.0f) << "tone=" << i / 100.0f;
            previous = coefficient;
        }
    }
}

TEST(Distortion, MixCrossfadesDryAndTrimmedWet) {
    EffectState state;
    float trim = distortion_trim(.5f);
    DistortionSetup dry = distortion_coefficients(.5f, 1.0f, 0.0f, trim, kRate);
    DistortionSetup wet = distortion_coefficients(.5f, 1.0f, 1.0f, trim, kRate);
    DistortionSetup half = distortion_coefficients(.5f, 1.0f, .5f, trim, kRate);
    for (float x : {0.0f, .1f, -.3f, .25f, .9f}) {
        float shaped = static_cast<float>(std::tanh(static_cast<double>(x * distortion_gain(.5f)))) * trim;
        EXPECT_EQ(x, distort(state, dry, x, 0)) << "x=" << x;  // Mix 0: the dry input, exactly
        EXPECT_NEAR(shaped, distort(state, wet, x, 0), 1e-6f) << "x=" << x;
        EXPECT_NEAR((x + shaped) * .5f, distort(state, half, x, 0), 1e-6f) << "x=" << x;
    }
    EXPECT_EQ(0.0f, state.history[0]);  // Tone open: the low-pass state is never touched
}

TEST(Distortion, DistortNearZeroDriveIsDry) {
    // Drive → 0: the effective Mix fades to 0 below kDistortionFadeDrive, so the output meets the skip's exact dry (Drive 0)
    // without a step.
    EffectState state;
    constexpr float drive = 1e-4f;
    DistortionSetup setup = distortion_coefficients(drive, 1.0f, 1.0f, distortion_trim(drive), kRate);
    for (int32_t i = -90; i <= 90; i++) {
        float x = i / 100.0f;
        EXPECT_NEAR(x, distort(state, setup, x, 0), 1e-3f) << "x=" << x;
    }
    // Can fail: the shaper alone at this Drive, tanh(x) × trim, is 0.13 below the input at x = 0.8.
    EXPECT_GT(.8 - std::tanh(.8 * distortion_gain(drive)) * distortion_trim(drive), .1);
    // From kDistortionFadeDrive up the Mix is the row's value.
    EXPECT_EQ(1.0f, distortion_coefficients(kDistortionFadeDrive, 1.0f, 1.0f, 1.0f, kRate).mix);
    EXPECT_EQ(.5f, distortion_coefficients(1.0f, 1.0f, .5f, 1.0f, kRate).mix);
}

}  // namespace
}  // namespace zenezing
