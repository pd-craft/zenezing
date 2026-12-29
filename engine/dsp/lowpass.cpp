#include "dsp/lowpass.h"

#include <cstddef>

namespace zenezing {

bool Lowpass::off(const SlotReader& slots, const EffectState& /*state*/) noexcept [[clang::nonblocking]] {
    return slots.value(kLowpassCutoffSlot) >= kLowpassOffHz;
}

void Lowpass::skip(EffectState& state, const float* /*bus*/, int32_t /*frames*/) noexcept [[clang::nonblocking]] {
    state.cleared = 1;
}

void Lowpass::settle(EffectState& state) noexcept [[clang::nonblocking]] {
    for (int32_t i = 0; i < 4; i++) state.history[i] = 0.0f;
    state.cleared = kSettledAtRest;
}

void Lowpass::prime(EffectState& state, const float* bus, const Biquad& filter) noexcept [[clang::nonblocking]] {
    // The steady state of the current input (DC gain 1), not silence, which clicks.
    for (int32_t channel = 0; channel < 2; channel++) {
        float x = bus[channel];
        const size_t hist = static_cast<size_t>(channel) * 2;
        state.history[hist] = (1.0f - filter.b0) * x;
        state.history[hist + 1] = (filter.b2 - filter.a2) * x;
    }
}

void Lowpass::run(const SlotReader& slots, EffectState& state, float* bus, int32_t frames, int32_t /*capacity*/,
                  int32_t sample_rate, float min_q) noexcept [[clang::nonblocking]] {
    const Biquad filter = biquad_lowpass(slots.value(kLowpassCutoffSlot), max_f(slots.value(kLowpassQSlot), min_q),
                                         static_cast<float>(sample_rate));
    if (state.cleared > 0) prime(state, bus, filter);
    state.cleared = 0;
    for (int32_t frame = 0; frame < frames; frame++) {
        const ptrdiff_t offset = static_cast<ptrdiff_t>(frame) * 2;
        bus[offset] = safe(filter.run(bus[offset], state.history[0], state.history[1]));
        bus[offset + 1] = safe(filter.run(bus[offset + 1], state.history[2], state.history[3]));
    }
}

}  // namespace zenezing
