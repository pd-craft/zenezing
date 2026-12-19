// Test scaffolding: the kernel's per-frame Reverb loop (fdn_coefficients once per block, fdn_frame per frame, the write
// counter wrapped at fdn_pre_frames, the running time advanced per frame) on memory the test owns.
#pragma once

#include <cstdint>
#include <functional>
#include <vector>

#include "dsp/reverb.h"

namespace zenezing::test {

class FdnLoop {
public:
    static constexpr int32_t kBlock = 256;
    using Signal = std::function<float(int32_t)>;

    explicit FdnLoop(int32_t rate, double clock = 0.0)
        : rate_(rate), pre_frames_(fdn_pre_frames(rate)), memory_(static_cast<size_t>(fdn_memory_floats(rate)), 0.0f) {
        state_.memory = memory_.data();
        state_.memory_floats = static_cast<int32_t>(memory_.size());
        state_.phase = clock;
    }

    FdnLoop(const FdnLoop& other) : rate_(other.rate_), pre_frames_(other.pre_frames_), memory_(other.memory_), state_(other.state_) {
        state_.memory = memory_.data();
    }
    FdnLoop& operator=(const FdnLoop&) = delete;

    // Frames [first, last) into left[n], right[n]; `first` is a block start (the setup is read at each block start).
    void run(int32_t first, int32_t last, const Signal& input, const Signal& freeze, const Signal& shimmer, float size,
             float decay, float pre_delay_ms, float tone, float mix, std::vector<float>& left, std::vector<float>& right) {
        FdnSetup setup{};
        for (int32_t n = first; n < last; n++) {
            if (n % kBlock == 0)
                setup = fdn_coefficients(size, decay, pre_delay_ms, tone, mix, freeze(n), rate_, state_.phase, kBlock, shimmer(n));
            float x = input(n);
            fdn_frame(state_, setup, x, x, left[n], right[n]);
            state_.write = (state_.write + 1) % pre_frames_;
            state_.phase += 1.0 / rate_;
        }
    }

private:
    int32_t rate_, pre_frames_;
    std::vector<float> memory_;
    EffectState state_;
};

inline float zero_signal(int32_t) { return 0.0f; }
inline float impulse_signal(int32_t n) { return n == 0 ? 1.0f : 0.0f; }

}  // namespace zenezing::test
