#include "dsp/distortion.h"

namespace zenezing {

namespace {
constexpr int32_t kDistortionTrimSteps = 32;  // midpoints of the trim's quarter-period RMS integral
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

}  // namespace zenezing
