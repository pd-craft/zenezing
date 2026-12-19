#pragma once

#include <cstdint>

namespace zenezing {

// Flushes denormal floats to zero on the calling thread (ARM64 FPCR.FZ; x86 MXCSR FTZ + DAZ): a decaying reverb or
// echo tail otherwise drops into denormals, which cost many times a normal multiply on some cores.
void flush_denormals() noexcept [[clang::nonblocking]];

// The calling thread's floating-point control register (ARM64 FPCR, x86 MXCSR; 0 elsewhere) and its restore: a
// render on a thread that is not the audio thread puts the thread's mode back afterwards.
uint64_t float_mode() noexcept;
void set_float_mode(uint64_t mode) noexcept;

}  // namespace zenezing
