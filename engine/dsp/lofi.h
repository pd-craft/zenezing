// Lo-Fi: hiss, a Tone band-limit (low-pass then low cut), and Wobble, a slow random pitch drift the kernel applies to
// every voice's step (it acts on the voices, not in the effect).
#pragma once

#include "dsp/dsp_math.h"
#include "dsp/effect_state.h"
#include "dsp/slot_reader.h"

namespace zenezing {

constexpr float kLoFiWobbleRateHz = 1.5f;     // a new random pitch target every 1 / rate s, smoothstep between: slow tape wow
constexpr float kLoFiWobbleCents = 25.0f;     // the drift's maximum at Wobble 1
constexpr float kLoFiNoiseLevel = .0631f;     // -24 dBFS: peak of the hiss at Noise 1, before the wet headroom
constexpr float kLoFiToneDarkHz = 2500.0f;    // band-limit low-pass at Tone 0 (old radio)
constexpr float kLoFiToneOpenHz = 20000.0f;   // just below Tone 1, which skips both filters
constexpr float kLoFiLowCutHz = 300.0f;       // band-limit low cut at Tone 0
constexpr float kLoFiLowCutOpenHz = 20.0f;    // just below Tone 1

// Parameter slots: 1 Noise, 2 Tone (Wobble is a parameter of its own, read by the kernel).
// History: 0–1 the Tone low-pass, 2–3 the low cut's low-pass.
constexpr int32_t kLoFiNoiseSlot = 1, kLoFiToneSlot = 2;

// Hiss peak level; Tone low-pass coefficient (1 = off); the low cut's low-pass coefficient (0 = off).
struct LoFiSetup {
    float noise, low_pass, low_cut;
};

// Wobble (0–1) → the voice-step factor at `seconds` of running time: up to ±kLoFiWobbleCents at 1; exactly 1 at 0 or below.
float lofi_wobble_ratio(float wobble, double seconds) noexcept [[clang::nonblocking]];
// Per-block values from Noise and Tone (0–1): Tone 1 skips both filters; below, the band narrows from
// kLoFiLowCutOpenHz–kLoFiToneOpenHz to kLoFiLowCutHz–kLoFiToneDarkHz, exponential in Hz.
LoFiSetup lofi_coefficients(float noise, float tone, int32_t sample_rate) noexcept [[clang::nonblocking]];
// One stereo frame: hiss added (independent per side), then the Tone band-limit over both.
void lofi_frame(EffectState& state, const LoFiSetup& setup, float left, float right, float& out_left, float& out_right) noexcept
    [[clang::nonblocking]];

// What the kernel calls for EffectKind::LoFi.
struct LoFi {
    static constexpr int32_t kSlotCount = kLoFiToneSlot + 1;
    // Two amounts (Wobble acts on the voices): off while Noise is 0 and Tone fully open.
    static bool off(const SlotReader& slots, const EffectState& state) noexcept [[clang::nonblocking]];
    static void skip(EffectState& state, const float* bus, int32_t frames) noexcept [[clang::nonblocking]];
    static void settle(EffectState& state) noexcept [[clang::nonblocking]];
    // The first block after a skip, before its frames.
    static void prime(EffectState& state, const float* bus) noexcept [[clang::nonblocking]];
    // `volume_db`: the volume of the bus, whose stage (Attenuation) comes before the Lo-Fi; the hiss follows it.
    static void run(const SlotReader& slots, EffectState& state, float* bus, int32_t frames, int32_t capacity,
                    int32_t sample_rate, float volume_db) noexcept [[clang::nonblocking]];
};

}  // namespace zenezing
