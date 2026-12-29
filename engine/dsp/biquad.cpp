#include "dsp/biquad.h"

namespace zenezing {

namespace {
constexpr float kLowpassMinHz = 10.0f, kLowpassMaxRateShare = .45f;
constexpr float kLowpassMinQ = .1f, kLowpassMaxQ = 10.0f;

Biquad normalise(float b0, float b1, float b2, float a0, float a1, float a2) noexcept [[clang::nonblocking]] {
    Biquad result;
    result.b0 = b0 / a0;
    result.b1 = b1 / a0;
    result.b2 = b2 / a0;
    result.a1 = a1 / a0;
    result.a2 = a2 / a0;
    return result;
}
}  // namespace

Biquad biquad_lowpass(float hz, float q, float sample_rate) noexcept [[clang::nonblocking]] {
    float omega = 2.0f * kPi * clamp_f(hz, kLowpassMinHz, sample_rate * kLowpassMaxRateShare) / sample_rate;
    float alpha = std::sin(omega) / (2.0f * clamp_f(q, kLowpassMinQ, kLowpassMaxQ)), cosine = std::cos(omega);
    return normalise((1.0f - cosine) * .5f, 1.0f - cosine, (1.0f - cosine) * .5f, 1.0f + alpha, -2.0f * cosine,
                     1.0f - alpha);
}

Biquad biquad_shelf(float hz, float db, bool high, float sample_rate) noexcept [[clang::nonblocking]] {
    float amplitude = std::pow(10.0f, db / 40.0f);
    float omega = 2.0f * kPi * min_f(hz, sample_rate * .45f) / sample_rate, cosine = std::cos(omega);
    float root = 2.0f * std::sqrt(amplitude) * std::sin(omega) / 2.0f * kSqrt2, sign = high ? -1.0f : 1.0f;
    float plus = amplitude + 1.0f, minus = amplitude - 1.0f;
    return normalise(amplitude * (plus - sign * minus * cosine + root), sign * 2.0f * amplitude * (minus - sign * plus * cosine),
                     amplitude * (plus - sign * minus * cosine - root), plus + sign * minus * cosine + root,
                     -sign * 2.0f * (minus + sign * plus * cosine), plus + sign * minus * cosine - root);
}

Biquad biquad_peak(float hz, float q, float db, float sample_rate) noexcept [[clang::nonblocking]] {
    float amplitude = std::pow(10.0f, db / 40.0f);
    float omega = 2.0f * kPi * min_f(hz, sample_rate * .45f) / sample_rate;
    float alpha = std::sin(omega) / (2.0f * q), cosine = std::cos(omega);
    return normalise(1.0f + alpha * amplitude, -2.0f * cosine, 1.0f - alpha * amplitude, 1.0f + alpha / amplitude,
                     -2.0f * cosine, 1.0f - alpha / amplitude);
}

Biquad biquad_highpass(float hz, float sample_rate) noexcept [[clang::nonblocking]] {
    float omega = 2.0f * kPi * min_f(hz, sample_rate * .45f) / sample_rate;
    float alpha = std::sin(omega) / kSqrt2, cosine = std::cos(omega);
    return normalise((1.0f + cosine) * .5f, -(1.0f + cosine), (1.0f + cosine) * .5f, 1.0f + alpha, -2.0f * cosine,
                     1.0f - alpha);
}

}  // namespace zenezing
