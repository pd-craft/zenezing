// The engine behind the C API's handle: a zenezing_engine is the Engine itself under an opaque name (no wrapper on the note
// path).
#pragma once

#include "api/zenezing_engine.h"
#include "core/engine.h"

namespace zenezing {

inline Engine* engine_of(zenezing_engine* engine) noexcept { return reinterpret_cast<Engine*>(engine); }
inline const Engine* engine_of(const zenezing_engine* engine) noexcept { return reinterpret_cast<const Engine*>(engine); }

}  // namespace zenezing
