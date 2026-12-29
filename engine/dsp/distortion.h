// Distortion: tanh shaper with a fixed auto-trim (no level follower), a Tone low-pass on the wet and a Mix crossfade.
#pragma once

#include "dsp/dsp_math.h"
#include "dsp/effect_state.h"
#include "dsp/slot_reader.h"

namespace zenezing {

constexpr float kDistortionMaxDrive = 30.0f;       // pre-gain 1 + 30 × Drive: gentle saturation near 0, near-square at Drive 1
constexpr float kDistortionTrimLevel = .25f;       // -12 dBFS: peak of the reference sine whose RMS the auto-trim keeps (a pad note at playing level)
constexpr float kDistortionToneDarkHz = 1000.0f;   // wet low-pass at Tone 0
constexpr float kDistortionToneOpenHz = 20000.0f;  // just below Tone 1, which skips the filter
constexpr float kDistortionFadeDrive = .05f;       // below this Drive the wet fades out to exact dry (smoothstep): no step where Drive 0 skips the effect

// Parameter slots: Drive, Tone, Mix.
constexpr int32_t kDistortionDriveSlot = 0, kDistortionToneSlot = 1, kDistortionMixSlot = 2;
// History slots: 0–1 the Tone low-pass, 2 the Drive of the cached trim, 3 the trim, 4 the effective Mix at the end of
// the last block.
constexpr int32_t kDistortionDriveHistory = 2, kDistortionTrimHistory = 3, kDistortionMixHistory = 4;

struct DistortionSetup {
    float gain, trim, tone, mix;  // pre-gain; auto-trim; Tone low-pass coefficient (1 = off); effective Mix 0 dry … 1 wet
    float mix_step;               // the Mix's change per frame within the block (0 = constant)
};

// Drive (0–1) → the shaper's pre-gain, 1 … 1 + kDistortionMaxDrive.
float distortion_gain(float drive) noexcept [[clang::nonblocking]];
// Auto-trim: the output gain that gives a sine of peak kDistortionTrimLevel the same RMS after tanh(gain · x) as dry
// (≈ 1 at Drive 0: no level step when Drive leaves 0). Distortion::run recomputes it on a Drive change only.
float distortion_trim(float drive) noexcept [[clang::nonblocking]];
// Tone (0–1) → the wet low-pass coefficient: exactly 1 (no filtering) at 1, darker below, exponential in Hz.
float distortion_tone_coefficient(float tone, int32_t sample_rate) noexcept [[clang::nonblocking]];
// Per-block values; `trim` = distortion_trim(drive), cached by the caller across blocks. The effective Mix =
// Mix × smoothstep(Drive / kDistortionFadeDrive): the output reaches exact dry as Drive reaches 0 (the skip).
DistortionSetup distortion_coefficients(float drive, float tone, float mix, float trim, int32_t sample_rate) noexcept
    [[clang::nonblocking]];

// One sample: tanh(gain · x) → Tone low-pass (skipped at Tone 1) → × trim → Mix with the undelayed dry input. Mix is a
// crossfade, not an added wet: the trimmed wet already sits at the dry level, so no wet headroom applies.
inline float distort(EffectState& state, const DistortionSetup& setup, float input, int32_t channel) noexcept
    [[clang::nonblocking]] {
    float wet = std::tanh(input * setup.gain);
    if (setup.tone < 1.0f) {
        wet = safe(state.history[channel] + setup.tone * (wet - state.history[channel]));
        state.history[channel] = wet;
    }
    return lerp(input, wet * setup.trim, setup.mix);
}

// What the kernel calls for EffectKind::Distortion.
struct Distortion {
    static constexpr int32_t kSlotCount = kDistortionMixSlot + 1;
    // Mix 0 or Drive 0.
    static bool off(const SlotReader& slots, const EffectState& state) noexcept [[clang::nonblocking]];
    static void skip(EffectState& state, const float* bus, int32_t frames) noexcept [[clang::nonblocking]];
    static void settle(EffectState& state) noexcept [[clang::nonblocking]];
    // The first block after a skip, before its frames; `gain` is that block's pre-gain.
    static void prime(EffectState& state, const float* bus, float gain) noexcept [[clang::nonblocking]];
    static void run(const SlotReader& slots, EffectState& state, float* bus, int32_t frames, int32_t capacity,
                    int32_t sample_rate) noexcept [[clang::nonblocking]];
};

}  // namespace zenezing
