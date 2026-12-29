// Reverb: input low cut → stereo pre-delay → 8-line feedback delay network (Hadamard mix), with Freeze (a latch that
// holds the tail) and Shimmer (+12 st in the loop). Size and Pre-delay changes glide; the dry signal passes undelayed.
#pragma once

#include "dsp/dsp_math.h"
#include "dsp/effect_state.h"
#include "dsp/slot_reader.h"

namespace zenezing {

constexpr float kReverbSizeMinScale = .25f;     // Size 0: lines at a quarter of their length (11–32 ms, a small room)
constexpr float kReverbModDepthMs = .5f;        // read wobble of lines 0–3 (about ±3 cents): breaks up metallic ringing
constexpr float kReverbLowCutHz = 100.0f;       // input low cut: low-end mud stays out of the tail; the dry path is untouched
constexpr float kReverbToneDarkHz = 1000.0f;    // in-loop damping at Tone 0
constexpr float kReverbToneOpenHz = 12000.0f;   // in-loop damping at Tone 1: some air absorption, never an undamped (metallic) tail
// The longest pre-delay, which sizes its ring: the max of the reverb.predelay row (shared catalogue/ParameterCatalogue.kt); a
// larger value is clamped to the ring.
constexpr float kReverbPreDelayMaxMs = 300.0f;
constexpr float kReverbInputGain = .5f;         // per line; with kReverbOutputGain a decaying note's wet RMS ≈ its dry RMS at Mix 1
constexpr float kReverbOutputGain = .5f;        // per output channel, over its four lines
constexpr float kReverbFreezeSeconds = .05f;    // Freeze crossfade (input mute, loop gain, damping, modulation, Shimmer)
constexpr float kReverbFreezeGain = .99995f;    // loop gain while frozen: just below 1, so rounding can never grow the tail (T60 over an hour)
constexpr float kReverbGlideMaxSlope = .5f;     // Size / Pre-delay change: each delay moves at most this many frames per frame (read speed 0.5–1.5, never frozen)
constexpr float kShimmerSemitones = 12.0f;      // the shift per trip round the loop
constexpr float kShimmerWindowMs = 60.0f;       // tap sweep: longer = smoother but more smeared, shorter = grainier; fits every line

// Line lengths at Size 1 (ms), lines 0–3 (modulated) and 4–7: unrelated lengths, 43–127 ms.
constexpr Float4 kReverbLineMsA{43.1f, 51.7f, 61.3f, 70.9f};
constexpr Float4 kReverbLineMsB{82.7f, 96.1f, 111.7f, 127.3f};
// Modulation rates of lines 0–3 (Hz): slow and unrelated, so no common beat.
constexpr Float4 kReverbModRatesHz{.37f, .51f, .67f, .83f};

// Parameter slots: 0 Size, 1 Decay (s), 2 Pre-delay (ms), 3 Tone, 4 Mix, 5 Freeze, 6 Shimmer (amount).
constexpr int32_t kReverbSizeSlot = 0, kReverbDecaySlot = 1, kReverbPreDelaySlot = 2, kReverbToneSlot = 3,
                  kReverbMixSlot = 4, kReverbFreezeSlot = 5, kReverbShimmerSlot = 6;
// History: 0–7 damping, 8–9 input low cut, 10 Freeze crossfade, 11 Shimmer phase, 12–19 the line delays now,
// 20 the pre-delay now; 21 the wet gain and 22 the Shimmer amount the last block ended with.
constexpr int32_t kReverbLowCutHistory = 8, kReverbFreezeHistory = 10, kShimmerPhaseHistory = 11, kReverbGlideHistory = 12,
                  kReverbWetHistory = 21, kShimmerAmountHistory = 22;

// The Reverb's parameter-only values, computed once per block.
struct FdnSetup {
    Float4 delay_a, delay_b;   // target line delays in whole frames
    Float4 gain_a, gain_b;     // per-line loop gain (Decay) at the target delays
    Float4 mod_a, mod_step_a;  // lines 0–3: read offset in frames at the next frame, its change per frame
    float tone, low_cut, pre_delay, wet, freeze_target, freeze_step;  // pre_delay: the target (frames)
    float wet_step, shimmer_amount_step;  // change of the wet gain and of the Shimmer amount per frame; 0 at rest
    float shimmer, shimmer_window, shimmer_step, shimmer_gain;  // amount 0–1; tap sweep (frames); phase step per frame; loop gain at the taps' mean delay
    int32_t line_frames, pre_frames, frames;
    // Set on the block's first frame: the line delays and the pre-delay at the next frame, their change per frame.
    Float4 glide_a, glide_b, glide_step_a, glide_step_b;
    float glide_pre, glide_pre_step;
    bool glide_ready;
};

// 8×8 Hadamard mix of the lines (a = 0–3, b = 4–7), scaled by 1/√8: orthonormal (energy kept) and its own inverse.
void hadamard8(Float4& a, Float4& b) noexcept [[clang::nonblocking]];
// Size (0–1) → the line-length factor, kReverbSizeMinScale … 1.
float reverb_size_scale(float size) noexcept [[clang::nonblocking]];
// Loop gain of a line of `line_seconds` for a decay time (T60): −60 dB after `decay_seconds`, never above kReverbFreezeGain.
float reverb_line_gain(float line_seconds, float decay_seconds) noexcept [[clang::nonblocking]];
// Tone (0–1) → the in-loop damping coefficient, exponential in Hz from kReverbToneDarkHz to kReverbToneOpenHz.
float reverb_tone_coefficient(float tone, float sample_rate) noexcept [[clang::nonblocking]];
// One frame of the Freeze crossfade: toward the target (0 or 1) by at most `step`.
float reverb_freeze_ramp(float freeze, float target, float step) noexcept [[clang::nonblocking]];
// Read delay (frames) of a Shimmer tap at `phase` (0–1): falls from `window` + the Hermite margin to the margin as the
// phase rises, so a phase step of (ratio − 1) / window per frame reads at `ratio` × speed (+12 st: 2×).
float shimmer_delay(float phase, float window) noexcept [[clang::nonblocking]];
// Crossfade weight of a Shimmer tap at `phase`: 0 at its jump (phase 0 or 1), 1 at 0.5, smoothstep between; the other
// tap (phase ± 0.5) gets 1 − weight, so the pair never exceeds its inputs.
float shimmer_weight(float phase) noexcept [[clang::nonblocking]];
// Frames per line: the longest line at Size 1, the modulation depth and a read margin.
int32_t fdn_line_frames(int32_t sample_rate) noexcept [[clang::nonblocking]];
// Frames of the stereo pre-delay ring: a whole number of line lengths, so the one write counter wraps here and serves
// the lines too.
int32_t fdn_pre_frames(int32_t sample_rate) noexcept [[clang::nonblocking]];
// Reverb memory (floats): the stereo pre-delay ring, then the 8 mono lines stored as 4 stereo pairs.
int32_t fdn_memory_floats(int32_t sample_rate) noexcept [[clang::nonblocking]];

// Per-block values; `phase` = the effect's running time (s), `frames` = the block length.
FdnSetup fdn_coefficients(float size, float decay, float pre_delay_ms, float tone, float mix, float freeze,
                          int32_t sample_rate, double phase, int32_t frames, float shimmer) noexcept [[clang::nonblocking]];

// One stereo frame. Left feeds the even lines, right the odd; lines 0–3 read with a slow modulation; each line is
// damped by Tone and scaled by its Decay gain, then mixed by hadamard8. Output = the dry input + the lines' sum × Mix
// × wet headroom. Freeze crossfades to: input muted, loop gain kReverbFreezeGain, no damping, modulation or Shimmer
// (whole-frame reads lose nothing), so the tail holds and stays bounded. state.write runs 0 … pre_frames − 1.
// `setup` is fresh per block (fdn_coefficients).
void fdn_frame(EffectState& state, FdnSetup& setup, float left, float right, float& out_left, float& out_right) noexcept
    [[clang::nonblocking]];

// What the kernel calls for EffectKind::Reverb.
struct Reverb {
    static constexpr int32_t kSlotCount = kReverbShimmerSlot + 1;
    static int32_t memory_floats(int32_t sample_rate, int32_t capacity) noexcept;
    // Mix 0, and no ramp down to it left to play.
    static bool off(const SlotReader& slots, const EffectState& state) noexcept [[clang::nonblocking]];
    // A block while it is off: the tank is cleared in slices (EffectState::cleared counts its floats) and the last gains are
    // forgotten, so it returns at its own gains into an empty tank.
    static void skip(EffectState& state, const float* bus, int32_t frames) noexcept [[clang::nonblocking]];
    // The first block after a skip, before its frames.
    static void prime(EffectState& state, const float* bus) noexcept [[clang::nonblocking]];
    static void run(const SlotReader& slots, EffectState& state, float* bus, int32_t frames, int32_t capacity,
                    int32_t sample_rate) noexcept [[clang::nonblocking]];
};

}  // namespace zenezing
