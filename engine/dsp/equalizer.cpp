#include "dsp/equalizer.h"

namespace zenezing {

Biquad eq_band(int32_t band, float db, float sample_rate) noexcept [[clang::nonblocking]] {
    return band == 0   ? biquad_shelf(kEqBassHz, db, false, sample_rate)
           : band == 1 ? biquad_peak(kEqMidHz, kEqMidQ, db, sample_rate)
                       : biquad_shelf(kEqTrebleHz, db, true, sample_rate);
}

void ThreeBandEq::run(const SlotReader& slots, EffectState& state, float* bus, int32_t frames, int32_t /*capacity*/,
                      int32_t sample_rate) noexcept [[clang::nonblocking]] {
    for (int32_t band = 0; band < kEqBands; band++) {
        float gain_db = clamp_f(slots.value(band), -kEqMaxDb, kEqMaxDb);
        int32_t h = band * 4;
        if (gain_db == 0.0f) {
            for (int32_t i = h; i < h + 4; i++) state.history[i] = 0.0f;
            continue;
        }
        Biquad filter = eq_band(band, gain_db, static_cast<float>(sample_rate));
        for (int32_t channel = 0; channel < 2; channel++) {
            float s1 = state.history[h + channel * 2], s2 = state.history[h + channel * 2 + 1];
            for (int32_t i = channel; i < frames * 2; i += 2) bus[i] = safe(filter.run(bus[i], s1, s2));
            state.history[h + channel * 2] = s1;
            state.history[h + channel * 2 + 1] = s2;
        }
    }
}

}  // namespace zenezing
