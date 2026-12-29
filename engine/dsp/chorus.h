// Chorus: three Hermite-read taps per side on a slow sine sweep, crossfaded into the dry signal; no feedback.
#pragma once

#include "dsp/dsp_math.h"
#include "dsp/effect_state.h"
#include "dsp/slot_reader.h"

namespace zenezing {

constexpr float kChorusLineSeconds = .25f;    // the ring: longer than the longest tap delay
constexpr float kChorusDelayMs = 7.0f;        // shortest read delay of a tap
constexpr float kChorusSweepMinMs = 1.0f;     // tap sweep at Depth 0: still a gentle movement, so a Chorus turned on by its Mix alone is heard as one
constexpr float kChorusSweepMaxMs = 8.0f;     // tap sweep at Depth 1 (longest delay 15 ms)
constexpr float kChorusRightPhase = 1.0f / 6.0f;  // the right side's taps sit halfway between the left's (three taps a third of a cycle apart)
constexpr float kChorusMaxRateHz = 20.0f;

// Parameter slots: Rate (Hz), Depth, Mix.
constexpr int32_t kChorusRateSlot = 0, kChorusDepthSlot = 1, kChorusMixSlot = 2;
// history: the LFO's cycle position (0–1); the blend and the sweep (frames, 0 = none) the last block ended with.
constexpr int32_t kChorusPhaseHistory = 0, kChorusBlendHistory = 1, kChorusSweepHistory = 2;

// Per side the read delays (frames) of the three taps at the block's first frame and their change per frame;
// blend = Mix × wet headroom (0 = dry) and its change per frame (0 at rest).
struct ChorusSetup {
    Float3 delay_left, delay_right, step_left, step_right;
    float blend, blend_step;
    float sweep;  // the tap sweep (frames) this block ends with
};

// Per-block values: `phase` = the LFO's cycle position (0–1) at the block's first frame, `rate` in Hz, `depth` and
// `mix` 0–1. Tap k reads kChorusDelayMs + sweep × (0.5 + 0.5 sin 2π(phase + k/3)), the right side kChorusRightPhase
// later in the cycle; sweep = kChorusSweepMinMs … kChorusSweepMaxMs over Depth. The delays move linearly in the block, from
// where `last_sweep` (ChorusSetup::sweep of the last block, 0 = none goes before) left them, so a Depth change never jumps
// a read position.
ChorusSetup chorus_coefficients(float mix, float rate, float depth, float phase, int32_t frames, int32_t sample_rate,
                                float last_sweep = 0.0f) noexcept [[clang::nonblocking]];

// One stereo frame: the input enters the ring at state.write; per side the mean of its three taps is crossfaded in by
// `blend` (a crossfade, so the level stays, and Mix 0 returns the input exactly); dry undelayed.
void chorus_frame(EffectState& state, ChorusSetup& setup, float left, float right, float& out_left, float& out_right) noexcept
    [[clang::nonblocking]];

// What the kernel calls for EffectKind::Chorus.
struct Chorus {
    static constexpr int32_t kSlotCount = kChorusMixSlot + 1;
    static int32_t memory_floats(int32_t sample_rate, int32_t capacity) noexcept;
    // Mix 0, and no ramp down to it left to play.
    static bool off(const SlotReader& slots, const EffectState& state) noexcept [[clang::nonblocking]];
    // A block while it is off: the ring keeps taking the input, so a return reads no stale sound.
    static void skip(EffectState& state, const float* bus, int32_t frames) noexcept [[clang::nonblocking]];
    static void run(const SlotReader& slots, EffectState& state, float* bus, int32_t frames, int32_t capacity,
                    int32_t sample_rate) noexcept [[clang::nonblocking]];
};

}  // namespace zenezing
