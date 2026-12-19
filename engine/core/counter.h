// The single-writer counter step shared by the engine and its trace: counters other threads read as relaxed atomics.
#pragma once

#include <atomic>
#include <cstdint>

namespace zenezing {

// One writer per counter: a plain load and store, no read-modify-write.
inline void add(std::atomic<int64_t>& counter, int64_t amount) noexcept [[clang::nonblocking]] {
    counter.store(counter.load(std::memory_order_relaxed) + amount, std::memory_order_relaxed);
}

}  // namespace zenezing
