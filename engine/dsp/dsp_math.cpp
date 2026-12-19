#include "dsp/dsp_math.h"

namespace zenezing {

float one_pole(float hz, float sample_rate) noexcept [[clang::nonblocking]] {
    return 1.0f - std::exp(-2.0f * kPi * min_f(hz, sample_rate * .45f) / sample_rate);
}

uint32_t hash2(uint32_t a, uint32_t b) noexcept [[clang::nonblocking]] {
    // Unsigned arithmetic wraps; the constants are the hash's fixed odd multipliers and offset.
    return a * 0x4473BBB1u + b * 0xCBA11D5Fu + 0x685835CFu;
}

}  // namespace zenezing
