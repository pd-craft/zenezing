// Fractional reads of one channel of an interleaved stereo ring. Header-only: they run several times per frame.
// `offset` is the ring's first frame inside `data`, `length` its frames; `position` ∈ (−length, length) takes one
// conditional wrap, no integer modulo.
#pragma once

#include "dsp/dsp_math.h"

namespace zenezing {

// Linear read.
inline float read_wrapped(const float* data, float position, int32_t channel, int32_t offset, int32_t length) noexcept
    [[clang::nonblocking]] {
    if (position < 0.0f) position += static_cast<float>(length);
    int32_t a = static_cast<int32_t>(position);
    float fraction = position - static_cast<float>(a);
    if (a >= length) a -= length;  // a tiny negative position can round up to exactly `length`
    int32_t b = a + 1 >= length ? a + 1 - length : a + 1;
    return lerp(data[(offset + a) * 2 + channel], data[(offset + b) * 2 + channel], fraction);
}

// 4-point Hermite read: a read speed well above 1 needs more than a linear read keeps.
inline float read_hermite_wrapped(const float* data, float position, int32_t channel, int32_t offset, int32_t length) noexcept
    [[clang::nonblocking]] {
    if (position < 0.0f) position += static_cast<float>(length);
    int32_t i = static_cast<int32_t>(position);
    float fraction = position - static_cast<float>(i);
    if (i >= length) i -= length;
    int32_t before = i == 0 ? length - 1 : i - 1, after = i + 1 >= length ? i + 1 - length : i + 1,
            next = after + 1 >= length ? after + 1 - length : after + 1;
    return hermite(data[(offset + before) * 2 + channel], data[(offset + i) * 2 + channel],
                   data[(offset + after) * 2 + channel], data[(offset + next) * 2 + channel], fraction);
}

}  // namespace zenezing
