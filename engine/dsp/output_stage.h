// The output stage after the mix, four separate stages run in this order on the interleaved output block:
// Low Cut → riding Limiter → soft clip → safety limiter. Each stage is causal per frame, so running them one after
// the other over a block equals running them interleaved per frame.
#pragma once

#include <array>

#include "dsp/biquad.h"

namespace zenezing {

constexpr float kLowCutHz = 150.0f;               // 12 dB/octave (2nd-order Butterworth high-pass)
constexpr float kLimiterStepDb = 3.0f;            // riding ceiling = −kLimiterStepDb × the Limiter choice (0 Off, 1 −3 dB, 2 −6 dB)
constexpr float kLimiterMaxChoice = 2.0f;
constexpr float kLimiterReleaseSeconds = .1f;     // zero lookahead (no added latency), instant attack
constexpr float kSafetyCeiling = .89125094f;      // −1 dBFS
constexpr float kSafetyReleaseSeconds = .05f;     // zero lookahead, instant attack; not an oversampled true-peak limiter

// Low Cut: the switch (0 off, 1 on; smoothed upstream) crossfades dry → high-passed with a per-frame ramp from the
// previous block's mix, so a switch never steps at a block edge.
class LowCutStage {
public:
    void configure(int32_t sample_rate) noexcept;
    // Audio thread only.
    void process(float* output, int32_t frames, int32_t channels, float mix) noexcept [[clang::nonblocking]];

private:
    Biquad filter_;
    std::array<float, 4> state_{};  // 2 × channel (+ 1), audio thread only
    float mix_last_ = 0.0f;         // the mix the previous block ended on, audio thread only
};

// Riding Limiter: turns peaks down to its ceiling before the soft clip knee; Off releases the riding gain back to 1
// over the same release instead of snapping (a snap ticks when Off is chosen during gain reduction).
class RidingLimiterStage {
public:
    void configure(int32_t sample_rate) noexcept;
    // Audio thread only. `choice`: 0 Off, 1 −3 dB, 2 −6 dB (smoothed upstream, so fractions occur).
    void process(float* output, int32_t frames, int32_t channels, float choice) noexcept [[clang::nonblocking]];

private:
    float release_ = 0.0f;
    float gain_ = 1.0f;  // audio thread only
};

// Soft clip: unity up to −6 dBFS, bounded below 1; always on.
void soft_clip_stage(float* output, int32_t frames, int32_t channels) noexcept [[clang::nonblocking]];

// Safety limiter: holds the output at or below kSafetyCeiling; always on.
class SafetyLimiterStage {
public:
    void configure(int32_t sample_rate) noexcept;
    // Audio thread only.
    void process(float* output, int32_t frames, int32_t channels) noexcept [[clang::nonblocking]];

private:
    float release_ = 0.0f;
    float gain_ = 1.0f;  // audio thread only
};

// The Low Cut mix at `frame` of a block of `frames`: a straight ramp from the previous block's mix to this one's.
float low_cut_mix_at(float from, float to, int32_t frame, int32_t frames) noexcept [[clang::nonblocking]];
// The riding Limiter's next gain: at once down to ceiling / level above the ceiling, else back toward 1 by `release` per frame.
float ride_gain(float gain, float level, float ceiling, float release) noexcept [[clang::nonblocking]];

}  // namespace zenezing
