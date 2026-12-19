#include "voice/clip.h"

#include <cmath>

namespace zenezing {

namespace {
constexpr float kSemitonesPerOctave = 12.0f;
}  // namespace

int32_t audible_frames(const float* samples, int32_t frames, int32_t channels) noexcept {
    for (int64_t i = static_cast<int64_t>(frames) * channels - 1; i >= 0; i--)
        if (std::fabs(samples[i]) >= kTrailingSilenceThreshold) return static_cast<int32_t>(i / channels) + 1;
    return 1;
}

int32_t voice_end_frames(int32_t audible, int32_t sample_rate) noexcept {
    int64_t cap = static_cast<int64_t>(kMaxNoteSeconds) * sample_rate;
    return audible < cap ? audible : static_cast<int32_t>(cap);
}

int64_t clip_bytes(int32_t frames, int32_t channels) noexcept {
    return static_cast<int64_t>(frames) * channels * static_cast<int64_t>(sizeof(float));
}

float pitch_ratio(int32_t semitones) noexcept [[clang::nonblocking]] {
    return std::exp2(static_cast<float>(semitones) / kSemitonesPerOctave);
}

}  // namespace zenezing
