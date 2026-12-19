#include "kernel_bus.h"

#include <gtest/gtest.h>

namespace zenezing::test {

KernelBus::KernelBus(EffectKind kind, std::vector<float> slots, bool wet_mix)
    : slot_count_(static_cast<int32_t>(slots.size())), kernel_(std::make_unique<MixerKernel>()) {
    initial_ = {0.0f, 1.0f, 0.0f};
    initial_.insert(initial_.end(), slots.begin(), slots.end());
    for (int32_t i = 0; i < slot_count_; i++) ids_.push_back(kFirstSlot + i);
    EffectDefinition effect;
    effect.kind = kind;
    effect.parameters = ids_.data();
    effect.parameter_count = slot_count_;
    effect.mix_parameter = 2;
    effect.wet_mix = wet_mix;
    BusDefinition bus;
    bus.is_output = true;
    bus.volume_parameter = 0;
    bus.pitch_parameter = 1;
    bus.effects = &effect;
    bus.effect_count = 1;
    MixerDefinition definition;
    definition.buses = &bus;
    definition.bus_count = 1;
    definition.initial_values = initial_.data();
    definition.parameter_count = static_cast<int32_t>(initial_.size());
    EXPECT_TRUE(kernel_->create(definition));
    kernel_->configure(kRate, kBlock);
}

void KernelBus::set(const std::vector<float>& slots) {
    ASSERT_EQ(slot_count_, static_cast<int32_t>(slots.size())) << "slot count";
    for (int32_t i = 0; i < slot_count_; i++) kernel_->set_parameter_now(kFirstSlot + i, slots[static_cast<size_t>(i)]);
}

void KernelBus::set_volume(float db) { kernel_->set_parameter_now(0, db); }

void KernelBus::set_mix(float db) { kernel_->set_parameter_now(2, db); }

void KernelBus::process(float* left, float* right, int32_t start, int32_t count) {
    float* bus = kernel_->bus_buffer(0);
    for (int32_t first = start; first < start + count; first += kBlock) {
        int32_t frames = start + count - first < kBlock ? start + count - first : kBlock;
        for (int32_t i = 0; i < frames; i++) {
            bus[i * 2] = left[first + i];
            bus[i * 2 + 1] = right[first + i];
        }
        kernel_->process_effect(0, 0, frames);
        for (int32_t i = 0; i < frames; i++) {
            left[first + i] = bus[i * 2];
            right[first + i] = bus[i * 2 + 1];
        }
    }
}

}  // namespace zenezing::test
