#include "dsp/distortion.h"

#include <cstddef>

#include "dsp/moving_gain.h"

namespace zenezing {

namespace {
constexpr int32_t kDistortionTrimSteps = 32;  // midpoints of the trim's quarter-period RMS integral

DistortionSetup prepare(const SlotReader& slots, EffectState& state, int32_t frames, int32_t sample_rate) noexcept
    [[clang::nonblocking]] {
    // The trim only on a Drive change: the smoothed Drive settles within a few blocks, then the cached value serves.
    float drive = saturate(slots.value(kDistortionDriveSlot));
    if (drive != state.history[kDistortionDriveHistory]) {
        state.history[kDistortionTrimHistory] = distortion_trim(drive);
        state.history[kDistortionDriveHistory] = drive;
    }
    DistortionSetup distortion =
        distortion_coefficients(drive, slots.value(kDistortionToneSlot), slots.value(kDistortionMixSlot),
                                state.history[kDistortionTrimHistory], sample_rate);
    // The effective Mix moves like the other gains; after a skip from dry, so the return never clicks.
    if (state.cleared > 0) hold_gain(state, kDistortionMixHistory, 0.0f);
    start_gains(state, frames, {{kDistortionMixHistory, &distortion.mix, &distortion.mix_step}});
    return distortion;
}
}  // namespace

float distortion_gain(float drive) noexcept [[clang::nonblocking]] { return 1.0f + saturate(drive) * kDistortionMaxDrive; }

float distortion_trim(float drive) noexcept [[clang::nonblocking]] {
    float gain = distortion_gain(drive), sum = 0.0f;
    for (int32_t i = 0; i < kDistortionTrimSteps; i++) {
        float phase = (static_cast<float>(i) + .5f) * (.5f * kPi / static_cast<float>(kDistortionTrimSteps));
        float y = std::tanh(gain * kDistortionTrimLevel * std::sin(phase));
        sum += y * y;
    }
    // dry RMS (level / √2) over the shaped RMS
    return kDistortionTrimLevel * std::sqrt(.5f * static_cast<float>(kDistortionTrimSteps) / sum);
}

float distortion_tone_coefficient(float tone, int32_t sample_rate) noexcept [[clang::nonblocking]] {
    return tone >= 1.0f ? 1.0f
                        : one_pole(kDistortionToneDarkHz *
                                       std::pow(kDistortionToneOpenHz / kDistortionToneDarkHz, saturate(tone)),
                                   static_cast<float>(sample_rate));
}

DistortionSetup distortion_coefficients(float drive, float tone, float mix, float trim, int32_t sample_rate) noexcept
    [[clang::nonblocking]] {
    DistortionSetup setup{};
    setup.gain = distortion_gain(drive);
    setup.trim = trim;
    setup.tone = distortion_tone_coefficient(tone, sample_rate);
    setup.mix = saturate(mix) * smooth(saturate(drive / kDistortionFadeDrive));
    setup.mix_step = 0.0f;
    return setup;
}

bool Distortion::off(const SlotReader& slots, const EffectState& /*state*/) noexcept [[clang::nonblocking]] {
    return slots.value(kDistortionMixSlot) <= 0.0f || slots.value(kDistortionDriveSlot) <= 0.0f;
}

void Distortion::skip(EffectState& state, const float* /*bus*/, int32_t /*frames*/) noexcept [[clang::nonblocking]] {
    state.cleared = 1;
}

void Distortion::settle(EffectState& state) noexcept [[clang::nonblocking]] {
    for (int32_t channel = 0; channel < 2; channel++) state.history[channel] = 0.0f;
    state.cleared = kSettledAtRest;
}

void Distortion::prime(EffectState& state, const float* bus, float gain) noexcept [[clang::nonblocking]] {
    // The Tone low-pass at the current shaped input, not silence; safe(), as at Tone 1 no frame writes it again.
    for (int32_t channel = 0; channel < 2; channel++) state.history[channel] = safe(std::tanh(bus[channel] * gain));
}

void Distortion::run(const SlotReader& slots, EffectState& state, float* bus, int32_t frames, int32_t /*capacity*/,
                     int32_t sample_rate) noexcept [[clang::nonblocking]] {
    DistortionSetup distortion = prepare(slots, state, frames, sample_rate);
    if (state.cleared > 0) prime(state, bus, distortion.gain);
    state.cleared = 0;
    for (int32_t frame = 0; frame < frames; frame++) {
        const ptrdiff_t offset = static_cast<ptrdiff_t>(frame) * 2;
        distortion.mix += distortion.mix_step;
        bus[offset] = safe(distort(state, distortion, bus[offset], 0));
        bus[offset + 1] = safe(distort(state, distortion, bus[offset + 1], 1));
    }
}

}  // namespace zenezing
