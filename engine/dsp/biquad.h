// Normalised biquad (a0 = 1, RBJ cookbook) run in transposed direct form II, and the designs the engine uses.
#pragma once

#include "dsp/dsp_math.h"

namespace zenezing {

struct Biquad {
    float b0 = 1.0f, b1 = 0.0f, b2 = 0.0f, a1 = 0.0f, a2 = 0.0f;

    // s1, s2: the two states of one channel; kept finite and bounded so a blown-up input cannot stick in them.
    float run(float x, float& s1, float& s2) const noexcept [[clang::nonblocking]] {
        float y = b0 * x + s1;
        s1 = safe(b1 * x - a1 * y + s2);
        s2 = safe(b2 * x - a2 * y);
        return y;
    }
};

// 2nd-order low-pass (12 dB/octave), DC gain 1; `hz` and `q` are clamped (limits: biquad.cpp).
Biquad biquad_lowpass(float hz, float q, float sample_rate) noexcept [[clang::nonblocking]];
// Low (high = false) or high shelf, slope 1; exact unity at 0 dB (b = a).
Biquad biquad_shelf(float hz, float db, bool high, float sample_rate) noexcept [[clang::nonblocking]];
// Peak at `hz` with quality `q`; exact unity at 0 dB (b = a).
Biquad biquad_peak(float hz, float q, float db, float sample_rate) noexcept [[clang::nonblocking]];
// 2nd-order Butterworth high-pass (12 dB/octave).
Biquad biquad_highpass(float hz, float sample_rate) noexcept [[clang::nonblocking]];

}  // namespace zenezing
