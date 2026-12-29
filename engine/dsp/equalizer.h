// 3-band EQ: Bass low shelf, Mid peak, Treble high shelf.
#pragma once

#include "dsp/biquad.h"
#include "dsp/effect_state.h"
#include "dsp/slot_reader.h"

namespace zenezing {

constexpr float kEqBassHz = 200.0f;     // low shelf
constexpr float kEqMidHz = 1000.0f;     // peak
constexpr float kEqMidQ = .7f;
constexpr float kEqTrebleHz = 2500.0f;  // high shelf: +6 dB here matches a +6 dB lift at 8 kHz over 4 octaves within 0.9 dB RMS (100 Hz–16 kHz)
constexpr float kEqMaxDb = 24.0f;
// Parameter slots: band 0 Bass, 1 Mid, 2 Treble (dB). History: 4 × band + 2 × channel (+ 1) = that band's two
// filter states on that channel.
constexpr int32_t kEqBands = 3;

// Band 0 Bass (low shelf), 1 Mid (peak), 2 Treble (high shelf) at `db`.
Biquad eq_band(int32_t band, float db, float sample_rate) noexcept [[clang::nonblocking]];

// What the kernel calls for EffectKind::ThreeBandEq.
struct ThreeBandEq {
    static constexpr int32_t kSlotCount = kEqBands;
    // A band at 0 dB is skipped with its states zeroed, the states its unity biquad holds, so the band resumes without a
    // click (the smoothed dB leaves 0 gradually); all three at 0 = the effect costs one clear per block.
    static void run(const SlotReader& slots, EffectState& state, float* bus, int32_t frames, int32_t capacity,
                    int32_t sample_rate) noexcept [[clang::nonblocking]];
};

}  // namespace zenezing
