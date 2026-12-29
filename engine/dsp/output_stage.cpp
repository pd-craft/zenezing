#include "dsp/output_stage.h"

#include <cstddef>

namespace zenezing {

namespace {

// The release toward 1, 1 − (1 − g)·r, stalls just below 1 in float (the step rounds away); above this gain the Off
// release ends at exactly 1, a step under 0.01 dB, so the stage returns to passing its input unchanged.
constexpr float kRidingSnapGain = .999f;

float release_coefficient(int32_t sample_rate, float seconds) noexcept {
    return std::exp(-1.0f / (static_cast<float>(sample_rate) * seconds));
}

}  // namespace

float low_cut_mix_at(float from, float to, int32_t frame, int32_t frames) noexcept [[clang::nonblocking]] {
    return from + (to - from) * static_cast<float>(frame + 1) / static_cast<float>(frames);
}

float ride_gain(float gain, float held, float ceiling, float release) noexcept [[clang::nonblocking]] {
    float needed = held > ceiling ? ceiling / held : 1.0f;
    return min_f(needed, needed - (needed - gain) * release);
}

void LowCutStage::configure(int32_t sample_rate) noexcept {
    filter_ = biquad_highpass(kLowCutHz, static_cast<float>(sample_rate));
    state_ = {};
    mix_last_ = 0.0f;
}

void LowCutStage::process(float* output, int32_t frames, int32_t channels, float mix) noexcept [[clang::nonblocking]] {
    float from = mix_last_;
    mix_last_ = mix;
    // The state a resting high-pass reaches on silence: no stale low end when it returns.
    if (mix == 0.0f && from == 0.0f) state_ = {};
    if (mix <= 0.0f && from <= 0.0f) return;
    int32_t filtered_channels = channels < 2 ? channels : 2;
    for (int32_t frame = 0; frame < frames; frame++) {
        float frame_mix = low_cut_mix_at(from, mix, frame, frames);
        for (int32_t channel = 0; channel < filtered_channels; channel++) {
            float& sample = output[static_cast<ptrdiff_t>(frame) * channels + channel];
            float x = sample;
            const size_t state_index = static_cast<size_t>(channel) * 2;
            sample = lerp(x, filter_.run(x, state_[state_index], state_[state_index + 1]), frame_mix);
        }
    }
}

void PeakHold::configure(int32_t sample_rate, float seconds) noexcept {
    // Rounded up: the closed parts alone span the hold time.
    part_frames_ = static_cast<int32_t>(std::ceil(static_cast<float>(sample_rate) * seconds / static_cast<float>(kParts)));
    clear();
}

float PeakHold::next(float level) noexcept [[clang::nonblocking]] {
    open_peak_ = max_f(open_peak_, level);
    float held = max_f(closed_peak_, open_peak_);
    if (++frame_ == part_frames_) {
        closed_[static_cast<size_t>(part_)] = open_peak_;
        part_ = (part_ + 1) % kParts;
        frame_ = 0;
        open_peak_ = 0.0f;
        closed_peak_ = 0.0f;
        for (float peak : closed_) closed_peak_ = max_f(closed_peak_, peak);
    }
    return held;
}

void PeakHold::clear() noexcept [[clang::nonblocking]] {
    closed_ = {};
    closed_peak_ = 0.0f;
    open_peak_ = 0.0f;
    part_ = 0;
    frame_ = 0;
}

void RidingLimiterStage::configure(int32_t sample_rate) noexcept {
    hold_.configure(sample_rate, kLimiterHoldSeconds);
    release_ = release_coefficient(sample_rate, kLimiterReleaseSeconds);
    gain_ = 1.0f;
    ceiling_last_ = 0.0f;
}

void RidingLimiterStage::process(float* output, int32_t frames, int32_t channels, float depth_db) noexcept
    [[clang::nonblocking]] {
    float depth = clamp_f(depth_db, 0.0f, kLimiterMaxDepthDb);
    if (depth == 0.0f) {
        hold_.clear();  // no old peak when the Limiter returns
        ceiling_last_ = kFullScale;
        if (gain_ == 1.0f) return;
    }
    const float ceiling_end = db_to_gain(-depth);
    const float ceiling_start = ceiling_last_ > 0.0f ? ceiling_last_ : ceiling_end;
    const float ceiling_step = (ceiling_end - ceiling_start) / static_cast<float>(frames);
    ceiling_last_ = ceiling_end;
    for (int32_t frame = 0; frame < frames; frame++) {
        float* samples = output + static_cast<ptrdiff_t>(frame) * channels;
        const float ceiling = ceiling_start + ceiling_step * static_cast<float>(frame + 1);
        if (depth > 0.0f) {
            float level = 0.0f;
            for (int32_t channel = 0; channel < channels; channel++) level = max_f(level, std::fabs(samples[channel]));
            gain_ = ride_gain(gain_, hold_.next(level), ceiling, release_);
        } else {
            gain_ = ride_gain(gain_, 0.0f, ceiling, release_);
            if (gain_ >= kRidingSnapGain) gain_ = 1.0f;
        }
        for (int32_t channel = 0; channel < channels; channel++) samples[channel] *= gain_;
    }
}

void cut_at_full_scale(float* output, int32_t frames, int32_t channels) noexcept [[clang::nonblocking]] {
    for (int32_t i = 0; i < frames * channels; i++) {
        const float x = output[i];
        output[i] = x > kFullScale ? kFullScale : x < -kFullScale ? -kFullScale : x;
    }
}

}  // namespace zenezing
