#include <gtest/gtest.h>

#include <cstdint>
#include <thread>

#include "core/spsc_queue.h"

namespace zenezing {
namespace {

constexpr uint32_t kCapacity = 8;

TEST(SpscQueue, FullQueueRefusesThePushAndKeepsItsItems) {
    SpscQueue<int32_t, kCapacity> queue;
    for (int32_t i = 0; i < static_cast<int32_t>(kCapacity); i++) EXPECT_TRUE(queue.push(i));
    EXPECT_FALSE(queue.push(99));
    int32_t item = -1;
    for (int32_t i = 0; i < static_cast<int32_t>(kCapacity); i++) {
        ASSERT_TRUE(queue.pop(item));
        EXPECT_EQ(item, i);
    }
    EXPECT_FALSE(queue.pop(item));
    EXPECT_TRUE(queue.push(7));  // room again after the pops
}

TEST(SpscQueue, PushOfSeveralIsAllOrNothing) {
    SpscQueue<int32_t, kCapacity> queue;
    int32_t five[] = {1, 2, 3, 4, 5};
    EXPECT_TRUE(queue.push(five, 5));
    EXPECT_FALSE(queue.push(five, 4));  // 5 + 4 > 8: nothing of it is queued
    EXPECT_EQ(queue.available(), 5u);
    EXPECT_TRUE(queue.push(five, 3));
    EXPECT_EQ(queue.available(), 8u);
}

TEST(SpscQueue, IndicesWrapAroundTheCapacity) {
    SpscQueue<int32_t, kCapacity> queue;
    int32_t item = 0;
    for (int32_t i = 0; i < 1000; i++) {
        ASSERT_TRUE(queue.push(i));
        ASSERT_TRUE(queue.pop(item));
        ASSERT_EQ(item, i);
    }
}

// One producer thread, one consumer thread (ThreadSanitizer in host-tsan): every item arrives once, in order; a full
// queue only makes the producer try again.
TEST(SpscQueue, ProducerAndConsumerThreadsKeepOrder) {
    constexpr uint64_t kItems = 200000;
    SpscQueue<uint64_t, 64> queue;
    std::thread producer([&queue] {
        uint64_t next = 0;
        while (next < kItems) {
            uint64_t batch[3] = {next, next + 1, next + 2};
            uint32_t count = next % 7 == 0 && next + 3 <= kItems ? 3u : 1u;
            if (queue.push(batch, count))
                next += count;
            else
                std::this_thread::yield();
        }
    });
    uint64_t received = 0, out_of_order = 0, item = 0;
    while (received < kItems) {
        if (queue.pop(item)) {
            if (item != received) out_of_order++;
            received++;
        } else {
            std::this_thread::yield();
        }
    }
    producer.join();
    EXPECT_EQ(out_of_order, 0u);
    EXPECT_FALSE(queue.pop(item));
}

}  // namespace
}  // namespace zenezing
