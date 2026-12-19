#include <gtest/gtest.h>

#include "dsp/voice.h"

namespace zenezing {
namespace {

TEST(Filter, SwellAttackTimeMapping) {
    EXPECT_FALSE(swell_on(0.0f));
    EXPECT_TRUE(swell_on(1.0f));
    EXPECT_FALSE(swell_on(.49f));
    EXPECT_TRUE(swell_on(.5f));
    for (int32_t rate : {44100, 48000, 96000}) {
        EXPECT_NEAR(rate * kSwellAttackSeconds, attack_frames(true, rate), 1e-2f) << "swell rate=" << rate;
        EXPECT_NEAR(rate * kVoiceAttackSeconds, attack_frames(false, rate), 1e-3f) << "manual rate=" << rate;
        EXPECT_GT(attack_frames(true, rate), attack_frames(false, rate));
    }
    EXPECT_EQ(kMinFadeFrames, attack_frames(false, 1000));  // the 2-frame floor
}

}  // namespace
}  // namespace zenezing
