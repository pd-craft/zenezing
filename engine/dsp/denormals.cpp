#include "dsp/denormals.h"

#include <cstdint>

#if defined(__x86_64__) || defined(__i386__)
#include <xmmintrin.h>
#endif

namespace zenezing {

namespace {
#if defined(__aarch64__)
constexpr uint64_t kFpcrFlushToZero = uint64_t{1} << 24;
#elif defined(__x86_64__) || defined(__i386__)
constexpr unsigned int kMxcsrFlushToZero = 0x8000;
constexpr unsigned int kMxcsrDenormalsAreZero = 0x0040;
#endif
}  // namespace

void flush_denormals() noexcept [[clang::nonblocking]] {
#if defined(__aarch64__)
    uint64_t fpcr = 0;
    asm volatile("mrs %0, fpcr" : "=r"(fpcr));
    asm volatile("msr fpcr, %0" : : "r"(fpcr | kFpcrFlushToZero));
#elif defined(__x86_64__) || defined(__i386__)
    _mm_setcsr(_mm_getcsr() | kMxcsrFlushToZero | kMxcsrDenormalsAreZero);
#endif
}

uint64_t float_mode() noexcept {
#if defined(__aarch64__)
    uint64_t fpcr = 0;
    asm volatile("mrs %0, fpcr" : "=r"(fpcr));
    return fpcr;
#elif defined(__x86_64__) || defined(__i386__)
    return _mm_getcsr();
#else
    return 0;
#endif
}

void set_float_mode(uint64_t mode) noexcept {
#if defined(__aarch64__)
    asm volatile("msr fpcr, %0" : : "r"(mode));
#elif defined(__x86_64__) || defined(__i386__)
    _mm_setcsr(static_cast<unsigned int>(mode));
#else
    static_cast<void>(mode);
#endif
}

}  // namespace zenezing
