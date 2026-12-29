// Gains that move linearly across a block, so a change makes no step at a block edge: an effect's history keeps the values
// its last block ended with.
#pragma once

#include <cstdint>
#include <initializer_list>

#include "dsp/effect_state.h"

namespace zenezing {

// The last history slot of an effect whose gains move across the block (start_gains): above 0 while its history holds the
// gains of a last block.
constexpr int32_t kGainsHeldHistory = kEffectHistoryFloats - 1;

// The change per frame that takes a value linearly from `from`, the last block's end, to `to` at this block's last frame.
inline float ramp_step(float from, float to, int32_t frames) noexcept [[clang::nonblocking]] {
    return (to - from) / static_cast<float>(frames);
}

// The gain a block starts from: where the last block ended (history `slot`), or `gain` when there is none to go on from
// (after configure, a bypass or a silent pad bus, or a value set at once), so a first note has its full level at once.
inline float ramp_start(const EffectState& state, int32_t slot, float gain) noexcept [[clang::nonblocking]] {
    return state.history[kGainsHeldHistory] > 0.0f ? state.history[slot] : gain;
}

inline void hold_gain(EffectState& state, int32_t slot, float gain) noexcept [[clang::nonblocking]] {
    state.history[slot] = gain;
    state.history[kGainsHeldHistory] = 1.0f;
}

// A gain that moves across the block: the history slot of its last value, its value now and its change per frame.
struct MovingGain {
    int32_t slot;
    float* gain;
    float* step;
};

// Every gain of an effect: the block starts where the last one ended (ramp_start), `step` takes it to the value it came
// with, and that value is held for the next block. All in one call: the first held gain would make the others count as held.
inline void start_gains(EffectState& state, int32_t frames, std::initializer_list<MovingGain> gains) noexcept
    [[clang::nonblocking]] {
    for (const MovingGain& moving : gains) {
        const float start = ramp_start(state, moving.slot, *moving.gain);
        state.history[moving.slot] = *moving.gain;
        *moving.step = ramp_step(start, *moving.gain, frames);
        *moving.gain = start;
    }
    state.history[kGainsHeldHistory] = 1.0f;
}

}  // namespace zenezing
