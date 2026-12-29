// The output stage after the mix, run in this order on the interleaved output block: Low Cut → riding Limiter → the cut
// at 0 dBFS. Each is causal per frame, so running them one after the other over a block equals running them interleaved
// per frame. With both stages off, a sample up to 0 dBFS passes bit for bit.
#pragma once

#include <array>

#include "dsp/biquad.h"

namespace zenezing {

constexpr float kLowCutHz = 150.0f;               // 12 dB/octave (2nd-order Butterworth high-pass)
constexpr float kLimiterMaxDepthDb = 6.0f;        // the lowest ceiling the Limiter takes: −6 dBFS
constexpr float kLimiterHoldSeconds = .015f;      // spans the peaks of a 34 Hz tone: the gain stands still between them
constexpr float kLimiterReleaseSeconds = .05f;    // zero lookahead (no added latency), instant attack
constexpr float kFullScale = 1.0f;                // 0 dBFS, where the output format ends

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

// The highest level of the last hold time (up to a quarter longer), kept as four closed parts and an open one: when the
// highest peak runs out, a lower one after it still counts.
class PeakHold {
public:
    void configure(int32_t sample_rate, float seconds) noexcept;
    // Audio thread only.
    float next(float level) noexcept [[clang::nonblocking]];
    void clear() noexcept [[clang::nonblocking]];

private:
    static constexpr int32_t kParts = 4;

    int32_t part_frames_ = 1;
    // Audio thread only, all below.
    std::array<float, kParts> closed_{};
    float closed_peak_ = 0.0f;
    float open_peak_ = 0.0f;
    int32_t part_ = 0;
    int32_t frame_ = 0;
};

// Riding Limiter: turns peaks down to its ceiling (sample peaks, not oversampled true peaks). The gain returns toward
// what the held peak needs, not toward 1: a gain that climbs while the sound is still loud cuts every next peak flat,
// heard as hiss. Off releases the riding gain back to 1 over the same release instead of snapping (a snap ticks when Off
// is chosen during gain reduction). The ceiling moves evenly across a block from the last block's, so a lower one makes no
// step at a block edge.
class RidingLimiterStage {
public:
    void configure(int32_t sample_rate) noexcept;
    // Audio thread only. `depth_db`: how far the ceiling lies below 0 dBFS, 0 = Off (smoothed upstream, so fractions
    // occur).
    void process(float* output, int32_t frames, int32_t channels, float depth_db) noexcept [[clang::nonblocking]];

private:
    PeakHold hold_;
    float release_ = 0.0f;
    float gain_ = 1.0f;  // audio thread only
    float ceiling_last_ = 0.0f;  // audio thread only; the ceiling the last block ended at, 0 = no block yet
};

// Cuts each sample at ±kFullScale, the last thing on the output. A NaN stays a NaN, so a test sees one: the mix into the
// output lets none in.
void cut_at_full_scale(float* output, int32_t frames, int32_t channels) noexcept [[clang::nonblocking]];

// The Low Cut mix at `frame` of a block of `frames`: a straight ramp from the previous block's mix to this one's.
float low_cut_mix_at(float from, float to, int32_t frame, int32_t frames) noexcept [[clang::nonblocking]];
// The riding Limiter's next gain: at once down to what the held peak needs (ceiling / held above the ceiling, else 1), or
// back up toward it by `release` per frame.
float ride_gain(float gain, float held, float ceiling, float release) noexcept [[clang::nonblocking]];

}  // namespace zenezing
