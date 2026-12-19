// Test scaffolding: seeded signals and the level, slope and spectrum measures the DSP tests share.
#pragma once

#include <cmath>
#include <cstdint>
#include <vector>

#include "dsp/biquad.h"

namespace zenezing::test {

constexpr double kTestPi = 3.14159265358979323846;

// Seeded noise in [-amplitude, amplitude]: 32-bit LCG (Numerical Recipes constants), top 24 bits as the unit value.
inline std::vector<float> noise(int32_t count, float amplitude, uint32_t seed) {
    std::vector<float> values(static_cast<size_t>(count));
    uint32_t state = seed;
    for (float& value : values) {
        state = state * 1664525u + 1013904223u;
        value = (2.0f * (static_cast<float>(state >> 8) * (1.0f / 16777216.0f)) - 1.0f) * amplitude;
    }
    return values;
}

inline double sum_squares(const std::vector<float>& left, const std::vector<float>& right, int32_t start, int32_t length) {
    double sum = 0.0;
    for (int32_t n = start; n < start + length; n++)
        sum += static_cast<double>(left[n]) * left[n] + static_cast<double>(right[n]) * right[n];
    return sum;
}

// 10 log10 of the mean square over both channels, i.e. 20 log10 of the RMS (amplitude dB).
inline double level_db(const std::vector<float>& left, const std::vector<float>& right, int32_t start, int32_t length) {
    return 10.0 * std::log10(sum_squares(left, right, start, length) / (2.0 * length));
}

// 10 log10 of the sum of squares over both channels: the energy of the span in dB.
inline double energy_db(const std::vector<float>& left, const std::vector<float>& right, int32_t start, int32_t length) {
    return 10.0 * std::log10(sum_squares(left, right, start, length));
}

inline float peak(const std::vector<float>& left, const std::vector<float>& right, int32_t from) {
    float result = 0.0f;
    for (size_t n = static_cast<size_t>(from); n < left.size(); n++)
        result = std::fmax(result, std::fmax(std::fabs(left[n]), std::fabs(right[n])));
    return result;
}

inline int32_t non_finite(const std::vector<float>& left, const std::vector<float>& right) {
    int32_t count = 0;
    for (size_t n = 0; n < left.size(); n++)
        if (!std::isfinite(left[n]) || !std::isfinite(right[n])) count++;
    return count;
}

// Least-squares slope of y over x.
inline double least_squares_slope(const std::vector<double>& x, const std::vector<double>& y) {
    double mean_x = 0.0, mean_y = 0.0;
    for (size_t i = 0; i < x.size(); i++) {
        mean_x += x[i];
        mean_y += y[i];
    }
    mean_x /= static_cast<double>(x.size());
    mean_y /= static_cast<double>(y.size());
    double sxy = 0.0, sxx = 0.0;
    for (size_t i = 0; i < x.size(); i++) {
        sxy += (x[i] - mean_x) * (y[i] - mean_y);
        sxx += (x[i] - mean_x) * (x[i] - mean_x);
    }
    return sxy / sxx;
}

// Levels (level_db) of `count` windows of `window` frames from `first`, and their centres in seconds.
inline void window_levels(const std::vector<float>& left, const std::vector<float>& right, int32_t first, int32_t window,
                          int32_t count, int32_t rate, std::vector<double>& levels, std::vector<double>& centres) {
    levels.assign(static_cast<size_t>(count), 0.0);
    centres.assign(static_cast<size_t>(count), 0.0);
    for (int32_t k = 0; k < count; k++) {
        int32_t start = first + k * window;
        levels[static_cast<size_t>(k)] = level_db(left, right, start, window);
        centres[static_cast<size_t>(k)] = (start + window / 2) / static_cast<double>(rate);
    }
}

// Magnitude in dB of a biquad at `hz`.
inline double biquad_db(const Biquad& f, double hz, double rate) {
    double w = 2.0 * kTestPi * hz / rate, c1 = std::cos(w), s1 = std::sin(w), c2 = std::cos(2.0 * w), s2 = std::sin(2.0 * w);
    double nr = f.b0 + f.b1 * c1 + f.b2 * c2, ni = -(f.b1 * s1 + f.b2 * s2);
    double dr = 1.0 + f.a1 * c1 + f.a2 * c2, di = -(f.a1 * s1 + f.a2 * s2);
    return 10.0 * std::log10((nr * nr + ni * ni) / (dr * dr + di * di));
}

}  // namespace zenezing::test
