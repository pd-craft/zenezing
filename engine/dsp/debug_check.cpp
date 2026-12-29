#include "dsp/debug_check.h"

#ifdef __ANDROID__
#include <cassert>
#else
#include <cstdio>
#include <cstdlib>
#endif

namespace zenezing {

// The one call out of real-time code the effect analysis cannot see into: it runs only on a programmer error in a
// debug build and ends the process, so the blocking print and abort never meet a running stream.
#pragma clang diagnostic push
#pragma clang diagnostic ignored "-Wfunction-effects"
void debug_check_failed(const char* expression, const char* file, int line) noexcept [[clang::nonblocking]] {
#ifdef __ANDROID__
    // An app's stderr goes nowhere on Android; bionic writes the text to logcat and to the crash report, then aborts.
    __assert2(file, line, "", expression);
#else
    std::fprintf(stderr, "ZENEZING check failed: %s at %s:%d\n", expression, file, line);
    std::abort();
#endif
}
#pragma clang diagnostic pop

}  // namespace zenezing
