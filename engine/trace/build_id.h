// The GNU build id of the binary this code is linked into, for the trace's set-up record.
#pragma once

#include <string>

namespace zenezing::trace {

// Not real-time. Lower-case hex as `readelf -n` prints it; empty when the binary has no build-id note.
std::string own_build_id();

}  // namespace zenezing::trace
