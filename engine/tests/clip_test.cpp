#include <gtest/gtest.h>

#include <cmath>
#include <vector>

#include "voice/clip.h"

namespace zenezing {
namespace {

TEST(Clip, AudibleEndIsTheLastFrameAtOrAboveTheThreshold) {
    std::vector<float> mono = {.5f, 0.0f, kTrailingSilenceThreshold, kTrailingSilenceThreshold * .99f, 0.0f};
    EXPECT_EQ(audible_frames(mono.data(), 5, 1), 3);
    std::vector<float> negative = {.5f, -kTrailingSilenceThreshold, 0.0f};
    EXPECT_EQ(audible_frames(negative.data(), 3, 1), 2);
    // Stereo: either channel keeps a frame.
    std::vector<float> stereo = {.1f, .1f, 0.0f, 1e-3f, 0.0f, 0.0f};
    EXPECT_EQ(audible_frames(stereo.data(), 3, 2), 2);
    std::vector<float> silent(8, 0.0f);
    EXPECT_EQ(audible_frames(silent.data(), 8, 1), 1);
}

TEST(Clip, VoiceEndIsCappedAtTheLongestNote) {
    EXPECT_EQ(voice_end_frames(1000, 44100), 1000);
    EXPECT_EQ(voice_end_frames(40 * 44100, 44100), kMaxNoteSeconds * 44100);
    EXPECT_EQ(voice_end_frames(30 * 48000, 48000), 30 * 48000);
}

TEST(Clip, BytesAreFloatFramesTimesChannels) {
    EXPECT_EQ(clip_bytes(179792, 2), 179792LL * 2 * 4);
    EXPECT_EQ(clip_bytes(1, 1), 4);
}

TEST(Clip, PitchRatioOfASemitoneShift) {
    EXPECT_EQ(pitch_ratio(0), 1.0f);
    EXPECT_FLOAT_EQ(pitch_ratio(12), 2.0f);
    EXPECT_FLOAT_EQ(pitch_ratio(-12), .5f);
    EXPECT_NEAR(pitch_ratio(3), 1.18920712f, 1e-6f);
    EXPECT_NEAR(pitch_ratio(2), 1.12246205f, 1e-6f);
}

}  // namespace
}  // namespace zenezing
