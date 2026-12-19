#include <gtest/gtest.h>

#include <cmath>
#include <functional>
#include <limits>
#include <vector>

#include "dsp/resonator.h"
#include "kernel_bus.h"
#include "test_signals.h"

namespace zenezing {
namespace {

constexpr int32_t kRate = test::KernelBus::kRate;

// The kernel's Resonator at Amount 1 with one resonator tuned to `hz`: `input` on both sides (mono sum = input);
// `output` gets each frame's ring, (output − input) / (wet headroom × kResonatorOutputGain).
void run(float hz, float decay, int32_t frames, const std::function<float(int32_t)>& input,
         const std::function<void(int32_t, float)>& output) {
    std::vector<float> slots(kResonatorTuneSlot + kResonatorCount, 0.0f);
    slots[kResonatorAmountSlot] = 1.0f;
    slots[kResonatorDecaySlot] = decay;
    slots[kResonatorTuneSlot] = hz;
    test::KernelBus bus(EffectKind::Resonator, slots);
    std::vector<float> x(static_cast<size_t>(frames));
    for (int32_t n = 0; n < frames; n++) x[n] = input(n);
    std::vector<float> left = x, right = x;
    bus.process(left.data(), right.data(), 0, frames);
    const float wet = kWetHeadroom * kResonatorOutputGain;
    int32_t uneven = 0;
    for (int32_t n = 0; n < frames; n++) {
        if (left[n] != right[n]) uneven++;
        output(n, (left[n] - x[n]) / wet);
    }
    EXPECT_EQ(0, uneven) << "frames where the ring differs between the sides";
}

TEST(Resonator, CoefficientsRingAtPitchAndDecay) {
    for (float hz : {146.832f, 440.0f, 1760.0f}) {
        // A sine at the resonator's pitch: after the build-up the ring sits at about the input's level (constant peak gain).
        double at_pitch = 0.0;
        run(hz, .5f, 2 * kRate, [hz](int32_t n) { return static_cast<float>(std::sin(2.0 * test::kTestPi * hz * n / kRate)); },
            [&](int32_t n, float y) {
                if (n >= kRate) at_pitch = std::fmax(at_pitch, std::fabs(y));
            });
        EXPECT_NEAR(1.0, at_pitch, .05) << "hz=" << hz;
        // An octave away it stays below -26 dB even at the shortest Decay.
        double off = 0.0;
        run(hz, .5f, 2 * kRate,
            [hz](int32_t n) { return static_cast<float>(std::sin(2.0 * test::kTestPi * hz * 2 * n / kRate)); },
            [&](int32_t n, float y) {
                if (n >= kRate) off = std::fmax(off, std::fabs(y));
            });
        EXPECT_LT(off, .05) << "hz=" << hz;
    }

    // An impulse rings down by 60 dB over the Decay time: a window starting at Decay holds ~60 dB less energy than the first.
    for (float decay : {.5f, 4.0f, 15.0f}) {
        int32_t window = kRate / 50, end = static_cast<int32_t>(decay * kRate);
        double first = 0.0, last = 0.0;
        run(440.0f, decay, end + window, [](int32_t n) { return n == 0 ? 1.0f : 0.0f; }, [&](int32_t n, float y) {
            if (n < window)
                first += static_cast<double>(y) * y;
            else if (n >= end)
                last += static_cast<double>(y) * y;
        });
        double db = 10.0 * std::log10(last / first);
        EXPECT_NEAR(-60.0, db, 1.5) << "decay=" << decay;
    }

    // No note (0 Hz), below 20 Hz, NaN or above 0.45 × the rate: off.
    for (float hz : {0.0f, 19.0f, std::numeric_limits<float>::quiet_NaN(), kRate * .46f}) {
        Float3 c = resonator_coefficients(hz, 4.0f, kRate);
        EXPECT_TRUE(c.x == 0.0f && c.y == 0.0f && c.z == 0.0f) << "hz=" << hz;
    }
}

}  // namespace
}  // namespace zenezing
