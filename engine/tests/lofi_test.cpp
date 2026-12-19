#include <gtest/gtest.h>

#include <cmath>
#include <limits>

#include "dsp/lofi.h"

namespace zenezing {
namespace {

constexpr int32_t kRate = 48000;
constexpr int32_t kBlock = 256;

double cents(float ratio) { return 1200.0 * std::log2(static_cast<double>(ratio)); }

TEST(LoFi, WobbleZeroIsUnity) {
    // Wobble 0 (or below, or NaN): the voice step is multiplied by exactly 1, so the dry path is untouched bit for bit.
    for (double seconds : {0.0, .3, 1.0 / 3, 59.99, 3600.5, 1e6})
        for (float wobble : {0.0f, -1.0f, std::numeric_limits<float>::quiet_NaN()})
            EXPECT_EQ(1.0f, lofi_wobble_ratio(wobble, seconds)) << "t=" << seconds << " wobble=" << wobble;

    // Wobble 1: within ±kLoFiWobbleCents, moving, and smooth from one block to the next (no pitch steps).
    double low = 0.0, high = 0.0, previous = cents(lofi_wobble_ratio(1.0f, 0.0)), step = 0.0;
    for (int32_t block = 1; block < 60 * kRate / kBlock; block++) {
        double c = cents(lofi_wobble_ratio(1.0f, block * static_cast<double>(kBlock) / kRate));
        low = std::fmin(low, c);
        high = std::fmax(high, c);
        step = std::fmax(step, std::fabs(c - previous));
        previous = c;
    }
    EXPECT_GE(low, -kLoFiWobbleCents - 1e-3);
    EXPECT_LE(high, kLoFiWobbleCents + 1e-3);
    EXPECT_GT(high - low, kLoFiWobbleCents);
    EXPECT_LT(step, 1.0);
}

TEST(LoFi, CoefficientsToneOpenSkipsBandLimitNarrowerBelow) {
    for (int32_t rate : {44100, 48000}) {
        LoFiSetup open = lofi_coefficients(0.0f, 1.0f, rate);
        EXPECT_EQ(0.0f, open.noise);
        EXPECT_EQ(1.0f, open.low_pass);
        EXPECT_EQ(0.0f, open.low_cut);
        LoFiSetup dark = lofi_coefficients(1.0f, 0.0f, rate);
        EXPECT_NEAR(kLoFiNoiseLevel * kWetHeadroom, dark.noise, 1e-7f);
        EXPECT_NEAR(one_pole(kLoFiToneDarkHz, static_cast<float>(rate)), dark.low_pass, 1e-6f);
        EXPECT_NEAR(one_pole(kLoFiLowCutHz, static_cast<float>(rate)), dark.low_cut, 1e-6f);
        float previous_low_pass = 0.0f, previous_low_cut = 1.0f;
        for (int32_t i = 0; i < 100; i++) {
            LoFiSetup setup = lofi_coefficients(0.0f, i / 100.0f, rate);
            EXPECT_GT(setup.low_pass, previous_low_pass) << "tone=" << i / 100.0f;  // the band opens upward …
            EXPECT_LT(setup.low_cut, previous_low_cut) << "tone=" << i / 100.0f;    // … and downward as Tone rises
            previous_low_pass = setup.low_pass;
            previous_low_cut = setup.low_cut;
        }
    }

    // Noise 0 and Tone open: the frame returns its input exactly (the kernel also skips the effect there).
    EffectState state;
    state.noise = 1;
    LoFiSetup rest = lofi_coefficients(0.0f, 1.0f, kRate);
    for (float x : {0.0f, .1f, -.7f, .99f}) {
        float left, right;
        lofi_frame(state, rest, x, -x, left, right);
        EXPECT_EQ(x, left);
        EXPECT_EQ(-x, right);
    }
}

}  // namespace
}  // namespace zenezing
