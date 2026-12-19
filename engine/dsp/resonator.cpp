#include "dsp/resonator.h"

#include <cstddef>

namespace zenezing {

Float3 resonator_coefficients(float hz, float decay_seconds, int32_t sample_rate) noexcept [[clang::nonblocking]] {
    float rate = static_cast<float>(sample_rate);
    if (!(hz >= kResonatorMinHz) || hz > rate * .45f) return Float3{0.0f, 0.0f, 0.0f};
    float radius = std::pow(.001f, 1.0f / (max_f(kMinDecaySeconds, decay_seconds) * rate));
    return Float3{2.0f * radius * std::cos(2.0f * kPi * hz / rate), radius * radius, (1.0f - radius * radius) * .5f};
}

void resonate(EffectState& state, float* bus, int32_t frames, int32_t capacity, float amount, float decay_seconds,
              const float* tunes, int32_t sample_rate) noexcept [[clang::nonblocking]] {
    float* memory = state.memory;
    auto& history = state.history;
    for (int32_t frame = 0; frame < frames; frame++) {
        const ptrdiff_t offset = static_cast<ptrdiff_t>(frame) * 2;
        memory[frame] = .5f * (bus[offset] + bus[offset + 1]);
        memory[capacity + frame] = 0.0f;
    }
    float x1 = history[kResonatorInputHistory], x2 = history[kResonatorInputHistory + 1];
    bool ringing = false;
    for (int32_t r = 0; r < kResonatorCount; r++) {
        Float3 c = resonator_coefficients(tunes[r], decay_seconds, sample_rate);
        const size_t hist = static_cast<size_t>(r) * 2;
        if (c.z == 0.0f) {
            history[hist] = 0.0f;
            history[hist + 1] = 0.0f;
            continue;
        }
        ringing = true;
        float y1 = history[hist], y2 = history[hist + 1], in1 = x1, in2 = x2;
        for (int32_t frame = 0; frame < frames; frame++) {
            float x = memory[frame], y = c.z * (x - in2) + c.x * y1 - c.y * y2;
            in2 = in1;
            in1 = x;
            y2 = y1;
            y1 = y;
            memory[capacity + frame] += y;
        }
        history[hist] = safe(y1);
        history[hist + 1] = safe(y2);
    }
    history[kResonatorInputHistory + 1] = frames > 1 ? memory[frames - 2] : x1;
    history[kResonatorInputHistory] = memory[frames - 1];
    if (!ringing) return;
    float wet = saturate(amount) * kWetHeadroom * kResonatorOutputGain;
    for (int32_t frame = 0; frame < frames; frame++) {
        float halo = wet * memory[capacity + frame];
        const ptrdiff_t offset = static_cast<ptrdiff_t>(frame) * 2;
        bus[offset] = safe(bus[offset] + halo);
        bus[offset + 1] = safe(bus[offset + 1] + halo);
    }
}

}  // namespace zenezing
