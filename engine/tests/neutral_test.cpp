#include <gtest/gtest.h>

#include <cmath>
#include <string>
#include <vector>

#include "dsp/dynamics.h"
#include "dsp/resonator.h"
#include "kernel_bus.h"
#include "master_chain.h"
#include "test_signals.h"

namespace zenezing {
namespace {

using test::KernelBus;
constexpr int32_t kBlocks = 20;

struct NeutralCase {
    const char* name;
    EffectKind kind;
    std::vector<float> on, neutral;
};

std::vector<float> resonator(float amount) {
    std::vector<float> slots(kResonatorTuneSlot + kResonatorCount, 0.0f);
    slots[kResonatorAmountSlot] = amount;
    slots[kResonatorDecaySlot] = 4.0f;
    slots[kResonatorTuneSlot] = 220.0f;
    return slots;
}

// Every effect kind at its neutral (off) value, with the slots it reads otherwise on.
std::vector<NeutralCase> cases() {
    return {
        {"Lowpass cutoff 20 kHz", EffectKind::Lowpass, {1000.0f, 2.0f}, {20000.0f, 2.0f}},
        {"Lowpass cutoff 22 kHz", EffectKind::Lowpass, {1000.0f, 2.0f}, {22000.0f, 2.0f}},
        {"Distortion Drive 0", EffectKind::Distortion, {.5f, .5f, 1.0f}, {0.0f, .5f, 1.0f}},
        {"Distortion Mix 0", EffectKind::Distortion, {.5f, .5f, 1.0f}, {.5f, .5f, 0.0f}},
        {"Echo Wet 0", EffectKind::Echo, {50.0f, .9f, 1.0f, 1.0f, .5f, 0.0f}, {50.0f, .9f, 1.0f, 0.0f, .5f, 0.0f}},
        {"Chorus Mix 0", EffectKind::Chorus, {.8f, 1.0f, 1.0f}, {.8f, 1.0f, 0.0f}},
        {"Chorus Mix 0, Depth 0", EffectKind::Chorus, {.8f, 0.0f, 1.0f}, {.8f, 0.0f, 0.0f}},
        {"Resonator Amount 0", EffectKind::Resonator, resonator(1.0f), resonator(0.0f)},
        {"Reverb Mix 0", EffectKind::Reverb, {.5f, 4.0f, 20.0f, 1.0f, 1.0f, 0.0f, .5f}, {.5f, 4.0f, 20.0f, 1.0f, 0.0f, 0.0f, .5f}},
        {"Reverb Mix 0, Freeze on", EffectKind::Reverb, {.5f, 4.0f, 20.0f, 1.0f, 1.0f, 1.0f, 0.0f},
         {.5f, 4.0f, 20.0f, 1.0f, 0.0f, 1.0f, 0.0f}},
        {"Lo-Fi Noise 0, Tone 1", EffectKind::LoFi, {0.0f, .5f, .5f}, {0.0f, 0.0f, 1.0f}},
        {"3-band EQ at 0 dB", EffectKind::ThreeBandEq, {6.0f, -4.0f, 6.0f}, {0.0f, 0.0f, 0.0f}},
        // DuckVolume: threshold, ratio, attack (s), release (s), make-up, knee, sidechain mix.
        {"DuckVolume ratio 1, make-up 0", EffectKind::DuckVolume, {-30.0f, 4.0f, .01f, .1f, 3.0f, 10.0f, 0.0f},
         {-30.0f, 1.0f, .01f, .1f, 0.0f, 10.0f, 0.0f}},
        // Ratio 4, no knee: the signal stays under the 0 dBFS threshold.
        {"DuckVolume under its threshold", EffectKind::DuckVolume, {-30.0f, 4.0f, .01f, .1f, 3.0f, 0.0f, 0.0f},
         {0.0f, 4.0f, .01f, .1f, 0.0f, 0.0f, 0.0f}},
        {"PitchShifter ratio 1", EffectKind::PitchShifter, {1.5f}, {1.0f}},
    };
}

// Noise on both sides (independent), `blocks` blocks from `frame`; returns input and output interleaved.
void run(KernelBus& bus, int32_t blocks, int32_t& frame, std::vector<float>& input, std::vector<float>& output) {
    int32_t count = blocks * KernelBus::kBlock;
    std::vector<float> left = test::noise(count, .6f, static_cast<uint32_t>(frame + 1));
    std::vector<float> right = test::noise(count, .6f, static_cast<uint32_t>(frame + 2));
    input.assign(static_cast<size_t>(count) * 2, 0.0f);
    for (int32_t i = 0; i < count; i++) {
        input[i * 2] = left[i];
        input[i * 2 + 1] = right[i];
    }
    bus.process(left.data(), right.data(), 0, count);
    output.assign(static_cast<size_t>(count) * 2, 0.0f);
    for (int32_t i = 0; i < count; i++) {
        output[i * 2] = left[i];
        output[i * 2 + 1] = right[i];
    }
    frame += count;
}

int32_t differing(const std::vector<float>& a, const std::vector<float>& b) {
    int32_t count = 0;
    for (size_t i = 0; i < a.size(); i++)
        if (a[i] != b[i]) count++;
    return count;
}

// Each effect at its neutral value returns its input bit for bit: from a fresh start and after it was on (its skip
// rule passes the input unchanged whatever state it holds).
TEST(Neutral, EachEffectAtItsNeutralValueReturnsItsInput) {
    for (const NeutralCase& c : cases()) {
        int32_t frame = 0;
        std::vector<float> input, output;
        KernelBus fresh(c.kind, c.neutral);
        run(fresh, kBlocks, frame, input, output);
        EXPECT_EQ(0, differing(input, output)) << c.name << ", fresh";

        KernelBus used(c.kind, c.on);
        run(used, kBlocks, frame, input, output);
        if (c.kind != EffectKind::PitchShifter)  // a ratio only: never in the bus path
            EXPECT_GT(differing(input, output), 0) << c.name << ": the on values change nothing, so the case proves nothing";
        used.set(c.neutral);
        run(used, kBlocks, frame, input, output);
        EXPECT_EQ(0, differing(input, output)) << c.name << ", after on";
    }
}

// The bus volume at 0 dB (Attenuation's rule) passes the input.
TEST(Neutral, VolumeZeroReturnsTheInput) {
    int32_t frame = 0;
    std::vector<float> input, output;
    KernelBus attenuation(EffectKind::Attenuation, {});
    attenuation.set_volume(-6.0f);
    run(attenuation, kBlocks, frame, input, output);
    EXPECT_GT(differing(input, output), 0) << "Attenuation at -6 dB";
    attenuation.set_volume(0.0f);
    run(attenuation, kBlocks, frame, input, output);
    EXPECT_EQ(0, differing(input, output)) << "Attenuation at 0 dB";
}

// The Compressor with no make-up passes a block untouched only when it holds no level to press down: in the first loud
// block after a quiet one it presses from the first frame, as its per-frame step does.
TEST(Neutral, CompressorLeavesItsRestInTheBlockThatGetsLoud) {
    constexpr int32_t block = KernelBus::kBlock;
    // Threshold -20 dB, ratio 4, attack 10 ms, release 100 ms, make-up 0, knee 10 dB, the input detected in full.
    KernelBus bus(EffectKind::DuckVolume, {-20.0f, 4.0f, .01f, .1f, 0.0f, 10.0f, 0.0f});
    const DynamicsSetup setup = dynamics_setup(-20.0f, 4.0f, 10.0f, 100.0f, 1.0f, 10.0f, 0.0f, KernelBus::kRate);
    std::vector<float> input = test::noise(2 * block, .8f, 11);
    for (int32_t n = 0; n < block; n++) input[n] *= .001f;
    std::vector<float> left = input, right = input, expected_left(input.size()), expected_right(input.size());
    EffectState state;
    for (size_t n = 0; n < input.size(); n++)
        dynamics_frame(state, setup, input[n], input[n], expected_left[n], expected_right[n]);
    bus.process(left.data(), right.data(), 0, 2 * block);
    EXPECT_NE(input[2 * block - 1], expected_left[2 * block - 1]) << "the loud block is pressed down";
    EXPECT_EQ(expected_left, left);
    EXPECT_EQ(expected_right, right);
}

// The whole chain at neutral values: a voice on a pad bus comes out exactly as on a bare output bus.
TEST(Neutral, WholeChainAtNeutralReturnsItsInput) {
    constexpr int32_t rate = 48000, block = 128, frames = rate / 2;
    std::vector<float> clip = test::noise(rate, .4f, 7);
    VoiceStart voice;
    voice.clip = ClipView{clip.data(), static_cast<int32_t>(clip.size())};
    voice.channels = 1;
    voice.frequency = rate;

    std::unique_ptr<MixerKernel> chain = test::MasterChain::neutral().build(rate, block);
    voice.bus = 4;
    chain->start(0, voice);
    std::vector<float> through(static_cast<size_t>(frames) * 2);
    chain->render(through.data(), frames, 2);

    const float initial[] = {0.0f, 1.0f};
    BusDefinition bare;
    bare.is_output = true;
    bare.volume_parameter = 0;
    bare.pitch_parameter = 1;
    MixerDefinition definition;
    definition.buses = &bare;
    definition.bus_count = 1;
    definition.initial_values = initial;
    definition.parameter_count = 2;
    auto plain = std::make_unique<MixerKernel>();
    ASSERT_TRUE(plain->create(definition));
    plain->configure(rate, block);
    voice.bus = 0;
    plain->start(0, voice);
    std::vector<float> direct(static_cast<size_t>(frames) * 2);
    plain->render(direct.data(), frames, 2);

    EXPECT_GT(test::peak(direct, direct, 0), .1f) << "the voice sounds";
    EXPECT_EQ(direct, through);
}

}  // namespace
}  // namespace zenezing
