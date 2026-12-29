#include "dsp/volume.h"

#include <cstddef>

#include "dsp/moving_gain.h"

namespace zenezing {

bool Attenuation::off(const SlotReader& slots, const EffectState& state) noexcept [[clang::nonblocking]] {
    return slots.value(kVolumeSlot) == 0.0f && ramp_start(state, kVolumeGainHistory, 1.0f) == 1.0f;
}

void Attenuation::skip(EffectState& state, const float* /*bus*/, int32_t /*frames*/) noexcept [[clang::nonblocking]] {
    hold_gain(state, kVolumeGainHistory, 1.0f);  // the input passed unchanged: the next block ramps from unity
}

void Attenuation::run(const SlotReader& slots, EffectState& state, float* bus, int32_t frames, int32_t /*capacity*/,
                      int32_t /*sample_rate*/) noexcept [[clang::nonblocking]] {
    const float volume = db_to_gain(slots.value(kVolumeSlot));
    float gain = volume, step = 0.0f;
    start_gains(state, frames, {{kVolumeGainHistory, &gain, &step}});
    if (gain == volume) {
        for (int32_t i = 0; i < frames * 2; i++) bus[i] = safe(bus[i] * volume);
        return;
    }
    for (int32_t frame = 0; frame < frames; frame++) {
        gain += step;
        const ptrdiff_t left = static_cast<ptrdiff_t>(frame) * 2;
        bus[left] = safe(bus[left] * gain);
        bus[left + 1] = safe(bus[left + 1] * gain);
    }
}

}  // namespace zenezing
