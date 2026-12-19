// Programmer-error checks for engine code: stop a debug build at the fault; compiled out with NDEBUG, where the
// call site clamps or skips the bad value instead.
#pragma once

namespace zenezing {

[[noreturn]] void debug_check_failed(const char* expression, const char* file, int line) noexcept [[clang::nonblocking]];

}  // namespace zenezing

#ifdef NDEBUG
// Macro required in C++17 for #condition, __FILE__, __LINE__ in the debug branch; sizeof avoids unused warnings.
#define ZENEZING_DEBUG_CHECK(condition) static_cast<void>(sizeof(condition))  // NOLINT(cppcoreguidelines-macro-usage)
#else
// Macro required in C++17 for #condition, __FILE__, __LINE__.
#define ZENEZING_DEBUG_CHECK(condition) /* NOLINT(cppcoreguidelines-macro-usage) */ \
    ((condition) ? static_cast<void>(0) : ::zenezing::debug_check_failed(#condition, __FILE__, __LINE__))
#endif
