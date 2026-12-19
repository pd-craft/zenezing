#include "dsp/output_stage.h"

#include <cstddef>

namespace zenezing {

namespace {

// The release 1 − (1 − g)·r stalls just below 1 in float (the step rounds away); above this gain the Off release
// ends at exactly 1, a step under 0.01 dB, so the stage returns to passing its input unchanged.
constexpr float kRidingSnapGain = .999f;

float release_coefficient(int32_t sample_rate, float seconds) noexcept {
    return std::exp(-1.0f / (static_cast<float>(sample_rate) * seconds));
}

}  // namespace

float low_cut_mix_at(float from, float to, int32_t frame, int32_t frames) noexcept [[clang::nonblocking]] {
    return from + (to - from) * static_cast<float>(frame + 1) / static_cast<float>(frames);
}

float ride_gain(float gain, float level, float ceiling, float release) noexcept [[clang::nonblocking]] {
    return min_f(level > ceiling ? ceiling / level : 1.0f, 1.0f - (1.0f - gain) * release);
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

void RidingLimiterStage::configure(int32_t sample_rate) noexcept {
    release_ = release_coefficient(sample_rate, kLimiterReleaseSeconds);
    gain_ = 1.0f;
}

void RidingLimiterStage::process(float* output, int32_t frames, int32_t channels, float choice) noexcept
    [[clang::nonblocking]] {
    float limiter = clamp_f(choice, 0.0f, kLimiterMaxChoice);
    if (limiter == 0.0f && gain_ == 1.0f) return;
    float ceiling = db_to_gain(-kLimiterStepDb * limiter);
    for (int32_t frame = 0; frame < frames; frame++) {
        float* samples = output + static_cast<ptrdiff_t>(frame) * channels;
        if (limiter > 0.0f) {
            float level = 0.0f;
            for (int32_t channel = 0; channel < channels; channel++) level = max_f(level, std::fabs(samples[channel]));
            gain_ = ride_gain(gain_, level, ceiling, release_);
        } else {
            gain_ = 1.0f - (1.0f - gain_) * release_;
            if (gain_ >= kRidingSnapGain) gain_ = 1.0f;
        }
        for (int32_t channel = 0; channel < channels; channel++) samples[channel] *= gain_;
    }
}

void soft_clip_stage(float* output, int32_t frames, int32_t channels) noexcept [[clang::nonblocking]] {
    for (int32_t i = 0; i < frames * channels; i++) output[i] = soft_clip(output[i]);
}

void SafetyLimiterStage::configure(int32_t sample_rate) noexcept {
    release_ = release_coefficient(sample_rate, kSafetyReleaseSeconds);
    gain_ = 1.0f;
}

void SafetyLimiterStage::process(float* output, int32_t frames, int32_t channels) noexcept [[clang::nonblocking]] {
    for (int32_t frame = 0; frame < frames; frame++) {
        float* samples = output + static_cast<ptrdiff_t>(frame) * channels;
        float peak = 0.0f;
        for (int32_t channel = 0; channel < channels; channel++) peak = max_f(peak, std::fabs(samples[channel]));
        float target = peak > kSafetyCeiling ? kSafetyCeiling / peak : 1.0f;
        gain_ = min_f(target, 1.0f - (1.0f - gain_) * release_);
        for (int32_t channel = 0; channel < channels; channel++) samples[channel] *= gain_;
    }
}

}  // namespace zenezing
