#include "master_chain.h"

#include <gtest/gtest.h>

namespace zenezing::test {

namespace {

using chain::EngineParameter;

// Master positions of the effects active() drives through a slot no engine parameter names.
constexpr int32_t kMasterDistortion = 3, kMasterPitchShifter = 6, kMasterCompressor = 10;

// A slot of the output bus's effect at `position`.
int32_t master_slot(int32_t position, int32_t slot) {
    const BusDefinition& output = chain::definition().buses[chain::kOutputBus];
    return output.effects[position].parameters[slot];
}

}  // namespace

int32_t kernel_id(EngineParameter parameter, int32_t lane) {
    int32_t id = chain::kernel_parameter(static_cast<int32_t>(parameter), lane);
    EXPECT_NE(kNoParameter, id) << "engine parameter " << static_cast<int32_t>(parameter) << " lane " << lane;
    return id;
}

void MasterChain::set(EngineParameter parameter, float value) {
    for (int32_t lane = 0; lane < chain::lane_count(static_cast<int32_t>(parameter)); lane++)
        values[kernel_id(parameter, lane)] = value;
}

MasterChain MasterChain::defaults() {
    const MixerDefinition& definition = chain::definition();
    MasterChain chain;
    chain.values.assign(definition.initial_values, definition.initial_values + definition.parameter_count);
    return chain;
}

MasterChain MasterChain::neutral() {
    MasterChain chain = defaults();
    chain.set(EngineParameter::MasterVolume, 0.0f);
    chain.set(EngineParameter::OutputEqTreble, 0.0f);
    chain.set(EngineParameter::Limiter, 0.0f);
    return chain;
}

MasterChain MasterChain::active() {
    MasterChain chain = defaults();
    chain.set(EngineParameter::InputEqBass, 3.0f);
    chain.set(EngineParameter::InputEqMid, -2.0f);
    chain.set(EngineParameter::InputEqTreble, 2.0f);
    chain.set(EngineParameter::LoFiWobble, .5f);
    chain.set(EngineParameter::LoFiNoise, .3f);
    chain.set(EngineParameter::LoFiTone, .6f);
    chain.values[master_slot(kMasterDistortion, 0)] = .3f;
    chain.set(EngineParameter::DelayMix, .5f);
    chain.set(EngineParameter::DelayFeedback, .5f);
    chain.set(EngineParameter::DelayMode, .5f);
    chain.set(EngineParameter::ChorusDepth, .5f);
    chain.set(EngineParameter::ChorusMix, .5f);
    chain.values[master_slot(kMasterPitchShifter, 0)] = 1.5f;
    chain.set(EngineParameter::ResonatorAmount, .5f);
    // A pentatonic set from A3 (220 Hz), as a bank's nine sounding notes would tune them.
    const float tunes[] = {220.0f, 246.94f, 277.18f, 329.63f, 369.99f, 440.0f, 493.88f, 554.37f, 659.26f};
    for (int32_t lane = 0; lane < chain::kPadCount; lane++)
        chain.values[kernel_id(EngineParameter::ResonatorTune, lane)] = tunes[lane];
    chain.set(EngineParameter::ReverbMix, .5f);
    chain.set(EngineParameter::ShimmerAmount, .5f);
    chain.set(EngineParameter::OutputEqBass, -2.0f);
    chain.set(EngineParameter::OutputEqMid, 1.0f);
    chain.values[master_slot(kMasterCompressor, 0)] = -20.0f;
    chain.set(EngineParameter::CompressorThreshold, -20.0f);
    chain.set(EngineParameter::CompressorRatio, 4.0f);
    chain.set(EngineParameter::CompressorMakeup, 3.0f);
    chain.set(EngineParameter::FilterCutoff, 3000.0f);
    chain.set(EngineParameter::DistortionDrive, .4f);
    chain.set(EngineParameter::LowCut, 1.0f);
    return chain;
}

std::unique_ptr<MixerKernel> MasterChain::build(int32_t sample_rate, int32_t block_frames) const {
    MixerDefinition definition = chain::definition();
    definition.initial_values = values.data();
    auto kernel = std::make_unique<MixerKernel>();
    EXPECT_TRUE(kernel->create(definition));
    kernel->configure(sample_rate, block_frames);
    return kernel;
}

int32_t master_effect(int32_t position) {
    const MixerDefinition& definition = chain::definition();
    int32_t index = position;
    for (int32_t bus = 0; bus < chain::kOutputBus; bus++) index += definition.buses[bus].effect_count;
    return index;
}

}  // namespace zenezing::test
