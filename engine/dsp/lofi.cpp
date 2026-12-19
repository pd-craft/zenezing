#include "dsp/lofi.h"

#include <limits>

namespace zenezing {

namespace {

constexpr uint32_t kWobbleSeed = 0x5EEDu;

// A fixed pseudo-random value in [−1, 1] per target index.
float wobble_target(uint32_t index) noexcept [[clang::nonblocking]] {
    return static_cast<float>(hash2(index, kWobbleSeed)) * (2.0f / static_cast<float>(std::numeric_limits<uint32_t>::max())) -
           1.0f;
}

// xorshift32 → [−1, 1).
float next_noise(uint32_t& seed) noexcept [[clang::nonblocking]] {
    seed ^= seed << 13u;
    seed ^= seed >> 17u;
    seed ^= seed << 5u;
    return static_cast<float>(static_cast<int32_t>(seed)) * (1.0f / 2147483648.0f);
}

float lofi_band(EffectState& state, const LoFiSetup& setup, float x, int32_t channel) noexcept [[clang::nonblocking]] {
    float toned = safe(state.history[channel] + setup.low_pass * (x - state.history[channel]));
    state.history[channel] = toned;
    float low = safe(state.history[2 + channel] + setup.low_cut * (toned - state.history[2 + channel]));
    state.history[2 + channel] = low;
    return toned - low;
}

}  // namespace

float lofi_wobble_ratio(float wobble, double seconds) noexcept [[clang::nonblocking]] {
    if (!(wobble > 0.0f)) return 1.0f;
    double position = std::fmax(0.0, seconds) * static_cast<double>(kLoFiWobbleRateHz), floor = std::floor(position);
    uint32_t index = static_cast<uint32_t>(static_cast<int64_t>(floor));
    float drift = lerp(wobble_target(index), wobble_target(index + 1), smooth(static_cast<float>(position - floor)));
    return std::exp2(saturate(wobble) * kLoFiWobbleCents / 1200.0f * drift);
}

LoFiSetup lofi_coefficients(float noise, float tone, int32_t sample_rate) noexcept [[clang::nonblocking]] {
    float open = saturate(tone), rate = static_cast<float>(sample_rate);
    LoFiSetup setup{};
    setup.noise = saturate(noise) * kLoFiNoiseLevel * kWetHeadroom;
    setup.low_pass = tone >= 1.0f ? 1.0f : one_pole(kLoFiToneDarkHz * std::pow(kLoFiToneOpenHz / kLoFiToneDarkHz, open), rate);
    setup.low_cut = tone >= 1.0f ? 0.0f : one_pole(kLoFiLowCutHz * std::pow(kLoFiLowCutOpenHz / kLoFiLowCutHz, open), rate);
    return setup;
}

void lofi_frame(EffectState& state, const LoFiSetup& setup, float left, float right, float& out_left, float& out_right) noexcept
    [[clang::nonblocking]] {
    out_left = left + setup.noise * next_noise(state.noise);
    out_right = right + setup.noise * next_noise(state.noise);
    if (setup.low_pass >= 1.0f) return;
    out_left = lofi_band(state, setup, out_left, 0);
    out_right = lofi_band(state, setup, out_right, 1);
}

}  // namespace zenezing
