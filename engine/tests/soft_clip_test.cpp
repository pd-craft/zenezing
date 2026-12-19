#include <gtest/gtest.h>

#include <cmath>

#include "dsp/dsp_math.h"

namespace zenezing {
namespace {

TEST(SoftClip, UnityBelowKnee) {
    const float knee = kSoftClipKnee;
    const float values[] = {-knee, -.5f, -.25f, -1e-3f, 0.0f, 1e-3f, .25f, .5f, knee};
    for (float x : values) EXPECT_EQ(x, soft_clip(x)) << "x=" << x;
}

TEST(SoftClip, Bounded) {
    const float knee = kSoftClipKnee;
    for (float input : {.6f, 1.0f, 2.0f, 10.0f, 1e6f}) {
        for (float x : {input, -input}) {
            float y = soft_clip(x);
            EXPECT_LT(std::fabs(y), 1.0f) << "x=" << x;
            EXPECT_EQ(std::signbit(x), std::signbit(y)) << "x=" << x;
            EXPECT_GE(std::fabs(y), knee) << "x=" << x;
        }
    }
    float previous = knee;
    for (float x = knee + 1e-3f; x <= 1e6f; x *= 1.5f) {
        float y = soft_clip(x);
        EXPECT_GT(y, previous) << "x=" << x;
        previous = y;
    }
    // Slope 1 at the knee: the curve differs from the identity by about d² / (1 − knee) = 2e-8 here.
    float probe = knee + 1e-4f;
    EXPECT_LT(std::fabs(soft_clip(probe) - probe), 1e-6f) << "x=" << probe;
}

}  // namespace
}  // namespace zenezing
