#include "master_chain.h"

#include <gtest/gtest.h>

#include <cmath>

#include "test_signals.h"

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

std::vector<float> sine_clip(double hz, float amplitude, int32_t rate) {
    std::vector<float> clip(static_cast<size_t>(rate));
    for (int32_t n = 0; n < rate; n++) clip[n] = amplitude * static_cast<float>(std::sin(2.0 * kTestPi * hz * n / rate));
    return clip;
}

Voice looping_voice(const std::vector<float>& clip, int32_t bus) {
    Voice voice;
    voice.clip = ClipView{clip.data(), static_cast<int32_t>(clip.size())};
    voice.channels = 1;
    voice.frequency = static_cast<int32_t>(clip.size());
    voice.bus = bus;
    voice.token = 1;
    voice.loop = true;
    return voice;
}

void append_render(MixerKernel& kernel, int32_t frames, std::vector<float>& output) {
    std::vector<float> part(static_cast<size_t>(frames) * 2);
    kernel.render(part.data(), frames, 2);
    output.insert(output.end(), part.begin(), part.end());
}

float max_step(const std::vector<float>& output, int32_t from) {
    float worst = 0.0f;
    for (size_t n = static_cast<size_t>(from) + 1; n < output.size() / 2; n++)
        worst = std::fmax(worst, std::fabs(output[n * 2] - output[(n - 1) * 2]));
    return worst;
}

float jump_at(const std::vector<float>& output, size_t frame, int32_t channel) {
    auto step = [&](size_t n) { return output[n * 2 + channel] - output[(n - 1) * 2 + channel]; };
    return std::fabs(step(frame) - .5f * (step(frame - 1) + step(frame + 1)));
}

GainMove move_gain(MasterChain chain, EngineParameter gain, double hz, float amplitude, int32_t block) {
    constexpr int32_t rate = 48000, drag_frames = rate * 16 / 1000, max_blocks = 2000;
    const std::vector<float> clip = sine_clip(hz, amplitude);
    const int32_t id = kernel_id(gain);
    GainMove result;
    std::vector<float> dry, wet;
    for (std::vector<float>* output : {&dry, &wet}) {
        chain.set(gain, output == &wet ? 1.0f : 0.0f);
        std::unique_ptr<MixerKernel> kernel = chain.build(rate, block);
        kernel->start(0, looping_voice(clip, 0));
        append_render(*kernel, 4 * rate, *output);
    }
    for (size_t i = static_cast<size_t>(rate) * 4; i < wet.size(); i++)
        result.wet_peak = std::fmax(result.wet_peak, std::fabs(wet[i] - dry[i]));

    chain.set(gain, 0.0f);
    std::unique_ptr<MixerKernel> kernel = chain.build(rate, block);
    kernel->start(0, looping_voice(clip, 0));
    std::vector<float> output;
    append_render(*kernel, rate / 10, output);
    std::vector<size_t> edges;
    std::vector<float> ways{0.0f};  // each block's change of the gain per frame
    auto run = [&](int32_t frames) {
        const float before = kernel->parameter(id);
        edges.push_back(output.size() / 2);
        append_render(*kernel, frames, output);
        ways.push_back((kernel->parameter(id) - before) / static_cast<float>(frames));
    };
    for (int32_t round = 0; round < 6; round++) {
        for (float target : {1.0f, .3f, 1.0f, 0.0f}) {
            run(block / 2 + round * 7);  // uneven lengths, so the change meets the sine at different phases
            kernel->set_target(id, target);
            for (int32_t i = 0; i * block < rate / 20 || (i < max_blocks && kernel->parameter(id) != target); i++) run(block);
            EXPECT_EQ(target, kernel->parameter(id)) << "the change is over";
        }
    }
    const size_t drag_start = edges.size();
    for (int32_t percent = 5; block <= drag_frames && percent <= 200; percent += 5) {
        kernel->set_target(id, static_cast<float>(percent <= 100 ? percent : 200 - percent) / 100.0f);
        for (int32_t frames = 0; frames < drag_frames; frames += block) run(block);
    }
    run(block);
    for (size_t i = 0; i + 1 < edges.size(); i++) {
        const float needed = .5f * result.wet_peak * std::fabs(ways[i + 1] - ways[i]);
        float& worst = i < drag_start ? result.jump_excess : result.drag_excess;
        for (int32_t channel = 0; channel < 2; channel++) worst = std::fmax(worst, jump_at(output, edges[i], channel) - needed);
    }
    return result;
}

}  // namespace zenezing::test
