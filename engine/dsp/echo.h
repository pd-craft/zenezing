// Echo / Delay: a stereo line with a Tape (wow) to Ping-Pong mode blend, Tone and a fixed low cut in the loop, a
// saturating write so the loop gain can never grow the repeats, and a Time change that glides or crossfades.
#pragma once

#include "dsp/dsp_math.h"
#include "dsp/effect_state.h"

namespace zenezing {

constexpr float kEchoLineSeconds = 5.01f;           // the line: the longest Time plus the read margins
constexpr float kEchoMaxFeedback = .95f;            // = the Feedback control's maximum; the loop gain never reaches 1
constexpr float kEchoSaturationKnee = .70794578f;   // -3 dBFS: repeats at playing level stay clean, louder sums saturate softly
constexpr float kEchoToneDarkHz = 800.0f;           // repeats' low-pass at Tone 0
constexpr float kEchoToneOpenHz = 20000.0f;         // just below Tone 1, which skips the filter
constexpr float kEchoLowCutHz = 60.0f;              // fixed in-loop low cut: below the lowest pads, keeps rumble from building up
constexpr float kEchoWowRateHz = .5f;               // Tape: slow wow on the read position
constexpr float kEchoWowDepthMs = 1.5f;             // Tape: wow depth (about ±8 cents at 0.5 Hz)
constexpr float kEchoGlideSeconds = .1f;            // Time change: one-pole time constant of the read delay
constexpr float kEchoGlideMaxSlope = 1.0f;          // Time change: read speed stays within 0…2 (at most an octave up, never reversed)
constexpr float kEchoJumpMs = 100.0f;               // a Time change above this crossfades two read taps instead of gliding (a glide this far would freeze or chirp the repeats)
constexpr float kEchoJumpFadeMs = 25.0f;            // that crossfade's length

// Parameter slots of an Echo entry; slot 2 is not read.
constexpr int32_t kEchoDelaySlot = 0, kEchoFeedbackSlot = 1, kEchoDrySlot = 3, kEchoWetSlot = 4, kEchoToneSlot = 5,
                  kEchoModeSlot = 6;

// The Echo's parameter-only values, computed once per block.
struct EchoSetup {
    double target, glide, jump;
    float feedback, tone, low_cut, dry, wet, ping_pong;
    float wow, wow_step, fade_step;  // Tape wow: read offset (frames) at the next frame and its change per frame; crossfade step per frame
    int32_t line_frames;
};

// The Echo's in-loop saturation: the soft clip curve with its own knee; |result| < 1 and slope ≤ 1, so the repeats cannot grow.
inline float echo_saturate(float x) noexcept [[clang::nonblocking]] { return soft_knee(x, kEchoSaturationKnee); }

// Tone (0–1) → the repeats' low-pass coefficient: exactly 1 (no filtering) at 1, darker below, exponential in Hz.
float echo_tone_coefficient(float tone, float sample_rate) noexcept [[clang::nonblocking]];
// Feedback (control value) → the loop gain, 0 … kEchoMaxFeedback.
float echo_feedback(float value) noexcept [[clang::nonblocking]];
// One frame of the Time glide: a one-pole toward the target, its step capped at kEchoGlideMaxSlope frames per frame.
double echo_glide(double delay, double target, double coefficient) noexcept [[clang::nonblocking]];

// Per-block values. `ping_pong`: Mode 0 Tape … 1 Ping-Pong; `tape`: the entry has a Mode slot (one without it is a
// plain echo without wow); `phase`: the effect's running time (s) at the block's first frame (the wow moves linearly
// within the block, one sine per block).
EchoSetup echo_coefficients(float delay_ms, float feedback, float dry, float wet, float tone, float ping_pong, bool tape,
                            int32_t line_frames, double phase, int32_t frames, int32_t sample_rate) noexcept
    [[clang::nonblocking]];

// One stereo frame. The repeats pass Tone and the low cut once per trip round the loop (each repeat darker); the line
// is written through echo_saturate, so it stays below 1 whatever the feedback. Ping-Pong feeds the input's mono sum
// into the left line and crosses the feedback, so the repeats alternate left and right. Dry is never delayed.
// Time change: a small one glides; one above kEchoJumpMs crossfades from the old read tap to a tap at the new delay
// over kEchoJumpFadeMs, both delays held (read speed 1), so the repeats never freeze or chirp; a further jump waits
// for the fade's end. history[channel]: the Tone low-pass; history[2 + channel]: the low cut's low-pass.
void echo_frame(EffectState& state, EchoSetup& setup, float left, float right, float& out_left, float& out_right) noexcept
    [[clang::nonblocking]];

}  // namespace zenezing
