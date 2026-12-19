#include "dsp/debug_check.h"

#include <cstdio>
#include <cstdlib>

namespace zenezing {

// The one call out of real-time code the effect analysis cannot see into: it runs only on a programmer error in a
// debug build and ends the process, so the blocking print and abort never meet a running stream.
#pragma clang diagnostic push
#pragma clang diagnostic ignored "-Wfunction-effects"
void debug_check_failed(const char* expression, const char* file, int line) noexcept [[clang::nonblocking]] {
    std::fprintf(stderr, "ZENEZING check failed: %s at %s:%d\n", expression, file, line);
    std::abort();
}
#pragma clang diagnostic pop

}  // namespace zenezing
