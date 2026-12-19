// Scalar maths shared by the DSP units: plain 3- and 4-lane structs and the helpers the kernel's arithmetic is written
// in. min, max and clamp ignore a NaN operand (std::fmin / std::fmax), so a NaN value clamps to the upper bound.
#pragma once

#include <cmath>
#include <cstdint>

namespace zenezing {

constexpr float kPi = 3.14159265358979323846f;
constexpr float kSqrt2 = 1.41421356237309504880f;
constexpr float kSoftClipKnee = .50118723f;  // -6 dBFS
// -6 dB: an effect's wet sum relative to its dry signal, so the wet adds headroom before the soft clip.
constexpr float kWetHeadroom = .50118723f;

struct Float3 {
    float x, y, z;
};

struct Float4 {
    float x, y, z, w;
};

inline Float4 operator+(Float4 a, Float4 b) noexcept [[clang::nonblocking]] { return {a.x + b.x, a.y + b.y, a.z + b.z, a.w + b.w}; }
inline Float4 operator-(Float4 a, Float4 b) noexcept [[clang::nonblocking]] { return {a.x - b.x, a.y - b.y, a.z - b.z, a.w - b.w}; }
inline Float4 operator*(Float4 a, Float4 b) noexcept [[clang::nonblocking]] { return {a.x * b.x, a.y * b.y, a.z * b.z, a.w * b.w}; }
inline Float4 operator*(Float4 a, float s) noexcept [[clang::nonblocking]] { return {a.x * s, a.y * s, a.z * s, a.w * s}; }
inline Float4 operator/(Float4 a, float s) noexcept [[clang::nonblocking]] { return {a.x / s, a.y / s, a.z / s, a.w / s}; }
inline Float4 operator*(float s, Float4 a) noexcept [[clang::nonblocking]] { return {s * a.x, s * a.y, s * a.z, s * a.w}; }

inline float min_f(float a, float b) noexcept [[clang::nonblocking]] { return std::fmin(a, b); }
inline float max_f(float a, float b) noexcept [[clang::nonblocking]] { return std::fmax(a, b); }
inline float clamp_f(float x, float low, float high) noexcept [[clang::nonblocking]] {
    return max_f(low, min_f(high, x));
}
inline double clamp_d(double x, double low, double high) noexcept [[clang::nonblocking]] {
    return std::fmax(low, std::fmin(high, x));
}
inline float saturate(float x) noexcept [[clang::nonblocking]] { return clamp_f(x, 0.0f, 1.0f); }
inline float lerp(float a, float b, float t) noexcept [[clang::nonblocking]] { return a + t * (b - a); }
inline float frac_f(float x) noexcept [[clang::nonblocking]] { return x - std::floor(x); }
inline double frac_d(double x) noexcept [[clang::nonblocking]] { return x - std::floor(x); }
inline float sign_f(float x) noexcept [[clang::nonblocking]] {
    return (x > 0.0f ? 1.0f : 0.0f) - (x < 0.0f ? 1.0f : 0.0f);
}

// Smoothstep over 0…1, the shape of every fade and crossfade.
inline float smooth(float x) noexcept [[clang::nonblocking]] {
    x = saturate(x);
    return x * x * (3.0f - 2.0f * x);
}

// A sample or filter state kept finite and bounded: NaN or infinity becomes 0, the rest is clamped to ±32.
inline float safe(float x) noexcept [[clang::nonblocking]] { return std::isfinite(x) ? clamp_f(x, -32.0f, 32.0f) : 0.0f; }

// Decibels → gain; -80 dB and below is silence, the top is +24 dB.
inline float db_to_gain(float db) noexcept [[clang::nonblocking]] {
    return db <= -80.0f ? 0.0f : std::pow(10.0f, clamp_f(db, -80.0f, 24.0f) / 20.0f);
}

// Unity up to `knee` (0 < knee < 1), then x/(1+x) shaped with slope 1 at the knee and bounded below 1.
inline float soft_knee(float x, float knee) noexcept [[clang::nonblocking]] {
    float magnitude = std::fabs(x);
    if (magnitude <= knee) return x;
    float over = (magnitude - knee) / (1.0f - knee);
    return sign_f(x) * (knee + (1.0f - knee) * over / (1.0f + over));
}

// The output soft clip: unity up to -6 dBFS, bounded below 1.
inline float soft_clip(float x) noexcept [[clang::nonblocking]] { return soft_knee(x, kSoftClipKnee); }

// Shortest decay time a decay → loop or pole gain mapping takes: guards it against a zero decay.
constexpr float kMinDecaySeconds = .05f;

// Frames a 4-point Hermite read keeps behind the write position: it reads two frames after its own position, and
// both must already be written.
constexpr int32_t kHermiteMinDelayFrames = 3;

// 4-point, 3rd-order Hermite (Catmull-Rom) between x0 (t = 0) and x1 (t = 1); xm1 and x2 are the outer neighbours.
inline float hermite(float xm1, float x0, float x1, float x2, float t) noexcept [[clang::nonblocking]] {
    float c1 = .5f * (x1 - xm1);
    float c2 = xm1 - 2.5f * x0 + 2.0f * x1 - .5f * x2;
    float c3 = .5f * (x2 - xm1) + 1.5f * (x0 - x1);
    return ((c3 * t + c2) * t + c1) * t + x0;
}

// One-pole low-pass coefficient a (y += a·(x − y)) for a cutoff in Hz, capped at 0.45 × the sample rate.
float one_pole(float hz, float sample_rate) noexcept [[clang::nonblocking]];

// A fixed pseudo-random 32-bit value for a pair of keys (a two-lane multiply-add hash).
uint32_t hash2(uint32_t a, uint32_t b) noexcept [[clang::nonblocking]];

}  // namespace zenezing
