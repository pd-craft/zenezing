// Test scaffolding: one output bus holding one effect, run through the kernel's per-effect step block by block.
#pragma once

#include <cstdint>
#include <memory>
#include <vector>

#include "dsp/mixer_kernel.h"

namespace zenezing::test {

// Parameter ids: 0 the bus volume (0 dB), 1 its pitch (1), 2… the effect's slots, every one it reads. Values are set
// directly (no smoothing), so each block sees exactly the value a test sets.
class KernelBus {
public:
    static constexpr int32_t kRate = 48000;
    static constexpr int32_t kBlock = 256;

    KernelBus(EffectKind kind, std::vector<float> slots);

    // Every slot's value, in slot order, for the following blocks.
    void set(const std::vector<float>& slots);
    // The bus volume (dB), for the following blocks.
    void set_volume(float db);
    // Runs frames [start, start + count) of `left` and `right` through the effect in place, kBlock frames at a time.
    void process(float* left, float* right, int32_t start, int32_t count);
    const EffectState& state() const { return kernel_->effect_state(0); }

private:
    static constexpr int32_t kFirstSlot = 2;
    std::vector<int32_t> ids_;
    std::vector<float> initial_;
    int32_t slot_count_;
    std::unique_ptr<MixerKernel> kernel_;
};

}  // namespace zenezing::test
