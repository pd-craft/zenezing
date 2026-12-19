// Lock-free single-producer single-consumer queue of plain structs: fixed power-of-two capacity, copies in and out,
// never blocks or allocates; a full queue refuses the push. One thread pushes, one other thread pops.
#pragma once

#include <array>
#include <atomic>
#include <cstdint>
#include <new>
#include <type_traits>

namespace zenezing {

template <typename T, uint32_t Capacity>
class SpscQueue {
    static_assert(Capacity > 0 && (Capacity & (Capacity - 1)) == 0, "capacity is a power of two");
    static_assert(std::is_trivially_copyable_v<T>, "items are plain structs copied into the slot");
    static_assert(std::atomic<uint32_t>::is_always_lock_free, "the indices are shared with the audio thread");

public:
    // Producer thread only. All `count` items or none; the consumer sees them together (one publish).
    bool push(const T* items, uint32_t count) noexcept [[clang::nonblocking]] {
        uint32_t write = write_.load(std::memory_order_relaxed);
        if (write - read_cache_ + count > Capacity) {
            // Acquire: the consumer's reads of the slots it freed happen before this producer overwrites them.
            read_cache_ = read_.load(std::memory_order_acquire);
            if (write - read_cache_ + count > Capacity) return false;
        }
        for (uint32_t i = 0; i < count; i++) slots_[(write + i) & kMask] = items[i];
        // Release: the slot contents are visible before the consumer sees the new write index.
        write_.store(write + count, std::memory_order_release);
        return true;
    }
    bool push(const T& item) noexcept [[clang::nonblocking]] { return push(&item, 1); }

    // Consumer thread only: items pushed and not yet popped (reloads the producer's index).
    uint32_t available() noexcept [[clang::nonblocking]] {
        // Acquire: pairs with the producer's release, so every slot counted here is readable.
        write_cache_ = write_.load(std::memory_order_acquire);
        return write_cache_ - read_.load(std::memory_order_relaxed);
    }
    // Consumer thread only.
    bool pop(T& item) noexcept [[clang::nonblocking]] {
        uint32_t read = read_.load(std::memory_order_relaxed);
        if (read == write_cache_ && available() == 0) return false;
        item = slots_[read & kMask];
        // Release: this slot is read before the producer can see it free and overwrite it.
        read_.store(read + 1, std::memory_order_release);
        return true;
    }

private:
    static constexpr uint32_t kMask = Capacity - 1;

    // Producer side: its index and its copy of the consumer's.
    alignas(std::hardware_destructive_interference_size) std::atomic<uint32_t> write_{0};
    uint32_t read_cache_ = 0;  // producer thread only
    // Consumer side: its index and its copy of the producer's.
    alignas(std::hardware_destructive_interference_size) std::atomic<uint32_t> read_{0};
    uint32_t write_cache_ = 0;  // consumer thread only
    alignas(std::hardware_destructive_interference_size) std::array<T, Capacity> slots_{};
};

}  // namespace zenezing
