#include <gtest/gtest.h>

#include <cmath>
#include <limits>
#include <memory>
#include <vector>

#include "dsp/output_stage.h"
#include "master_chain.h"
#include "test_signals.h"

namespace zenezing {
namespace {

constexpr int32_t kRate = 48000;
constexpr int32_t kBlock = 128;
constexpr float kNaN = std::numeric_limits<float>::quiet_NaN();
constexpr float kInfinity = std::numeric_limits<float>::infinity();

// A looping noise voice on each pad.
void start_voices(MixerKernel& kernel, const std::vector<float>& clip) {
    for (int32_t pad = 0; pad < chain::kPadCount; pad++) {
        Voice voice;
        voice.clip = ClipView{clip.data(), static_cast<int32_t>(clip.size())};
        voice.channels = 1;
        voice.frequency = kRate;
        voice.bus = pad;
        voice.token = pad + 1;
        voice.loop = true;
        kernel.start(pad, voice);
    }
}

// A non-finite value is skipped: the target keeps its last finite value, and rendering stays finite.
TEST(BadInput, NonFiniteValueIsSkipped) {
    std::unique_ptr<MixerKernel> kernel = test::MasterChain::active().build(kRate, kBlock);
    std::vector<float> clip = test::noise(kRate, .5f, 5);
    start_voices(*kernel, clip);
    for (int32_t id = 0; id < chain::definition().parameter_count; id++) {
        float before = kernel->target(id);
        for (float bad : {kNaN, kInfinity, -kInfinity}) {
            kernel->set_target(id, bad);
            kernel->set_parameter_now(id, bad);
        }
        EXPECT_EQ(before, kernel->target(id)) << "id " << id;
        EXPECT_EQ(before, kernel->parameter(id)) << "id " << id;
    }
    std::vector<float> output(static_cast<size_t>(kRate) * 2);
    kernel->render(output.data(), kRate, 2);
    EXPECT_EQ(0, test::non_finite(output, output));
}

// Samples that are no number or infinite (a broken clip): the mix of the pad buses keeps them out, so none leaves the
// engine at any Limiter step.
TEST(BadInput, NonFiniteSamplesNeverLeaveTheEngine) {
    std::vector<float> clip = test::noise(kRate, .5f, 7);
    for (size_t n = 1000; n < clip.size(); n += 1000) clip[n] = n % 3000 == 0 ? kNaN : n % 2000 == 0 ? kInfinity : -kInfinity;
    for (test::MasterChain chain : {test::MasterChain::neutral(), test::MasterChain::active()}) {
        for (float depth_db : {0.0f, 1.0f, 3.0f, 6.0f}) {
            chain.set(chain::EngineParameter::Limiter, depth_db);
            std::unique_ptr<MixerKernel> kernel = chain.build(kRate, kBlock);
            start_voices(*kernel, clip);
            std::vector<float> output(static_cast<size_t>(kRate) * 2);
            kernel->render(output.data(), kRate, 2);
            EXPECT_EQ(0, test::non_finite(output, output)) << "depth " << depth_db;
            EXPECT_GT(test::peak(output, output, 0), .1f) << "depth " << depth_db << ": the rest sounds";
        }
    }
}

// A bad sample costs the frames that read it (its own and the one before, which reads ahead) and nothing else: silent
// there, every other frame bit for bit as without it.
TEST(BadInput, NonFiniteSampleSilencesOnlyItsFrames) {
    constexpr int32_t kBadFrame = 5000;
    const std::vector<float> clean = test::noise(kRate, .5f, 7);
    auto rendered = [](const std::vector<float>& clip) {
        std::unique_ptr<MixerKernel> kernel = test::MasterChain::neutral().build(kRate, kBlock);
        kernel->start(0, test::looping_voice(clip, 0));
        std::vector<float> output;
        test::append_render(*kernel, kRate, output);
        return output;
    };
    const std::vector<float> expected = rendered(clean);
    for (float bad : {kNaN, kInfinity, -kInfinity}) {
        std::vector<float> clip = clean;
        clip[kBadFrame] = bad;
        const std::vector<float> output = rendered(clip);
        for (int32_t n = 0; n < kRate; n++) {
            const bool reads_bad = n == kBadFrame || n == kBadFrame - 1;
            ASSERT_EQ(reads_bad ? 0.0f : expected[static_cast<size_t>(n) * 2], output[static_cast<size_t>(n) * 2])
                << bad << ", frame " << n;
        }
    }
}

// Half a second of nothing but bad samples, every effect switched on or off in the middle of it (the filters prime on
// them, a resting line records them): afterwards no filter, delay line, tank or envelope holds one, and the rest sounds.
// The pad Distortion also alone: behind the pad Lowpass it never meets a bad sample.
TEST(BadInput, NonFiniteSamplesStayInNoEffect) {
    std::vector<float> clip = test::noise(kRate, .5f, 7);
    for (int32_t n = 0; n < kRate / 2; n++) clip[n] = n % 3 == 0 ? kNaN : n % 3 == 1 ? kInfinity : -kInfinity;
    const test::MasterChain neutral = test::MasterChain::neutral(), active = test::MasterChain::active();
    test::MasterChain distorted = neutral;
    distorted.set(chain::EngineParameter::DistortionDrive, .4f);
    struct Switch {
        const char* name;
        const test::MasterChain &from, &to;
    };
    for (const Switch& change : {Switch{"switched on", neutral, active}, Switch{"switched off", active, neutral},
                                 Switch{"pad Distortion switched on", neutral, distorted}}) {
        SCOPED_TRACE(change.name);
        std::unique_ptr<MixerKernel> kernel = change.from.build(kRate, kBlock);
        start_voices(*kernel, clip);
        std::vector<float> output;
        test::append_render(*kernel, kRate / 4, output);
        const std::vector<float>& values = change.to.values;
        for (size_t id = 0; id < values.size(); id++) kernel->set_target(static_cast<int32_t>(id), values[id]);
        test::append_render(*kernel, kRate / 2, output);
        EXPECT_EQ(0, test::non_finite(output, output));
        EXPECT_GT(test::peak(output, output, kRate), .1f) << "the good half sounds";
        int32_t effects = 0;
        for (int32_t bus = 0; bus < chain::definition().bus_count; bus++) effects += chain::definition().buses[bus].effect_count;
        for (int32_t effect = 0; effect < effects; effect++) {
            const EffectState& state = kernel->effect_state(effect);
            EXPECT_TRUE(std::isfinite(state.envelope)) << "effect " << effect;
            int32_t bad = 0;
            for (float value : state.history) bad += std::isfinite(value) ? 0 : 1;
            for (int32_t i = 0; i < state.memory_floats; i++) bad += std::isfinite(state.memory[i]) ? 0 : 1;
            EXPECT_EQ(0, bad) << "effect " << effect;
        }
    }
}

// Values far outside every control's range are clamped where the kernel uses them: the output stays finite and at or
// below 0 dBFS, where the last cut of the output holds it, and no read leaves its memory (AddressSanitizer). Range
// clamping per catalogue row comes with the catalogue; this is the kernel's own guard.
TEST(BadInput, OutOfRangeValuesAreClampedWhereUsed) {
    std::vector<float> clip = test::noise(kRate, .5f, 6);
    for (float extreme : {1e9f, -1e9f, std::numeric_limits<float>::max(), -std::numeric_limits<float>::max(), 0.0f}) {
        test::MasterChain chain = test::MasterChain::active();
        for (float& value : chain.values) value = extreme;
        std::unique_ptr<MixerKernel> kernel = chain.build(kRate, kBlock);
        start_voices(*kernel, clip);
        std::vector<float> output(static_cast<size_t>(kRate) * 2);
        kernel->render(output.data(), kRate, 2);
        EXPECT_EQ(0, test::non_finite(output, output)) << "every value " << extreme;
        EXPECT_LE(test::peak(output, output, 0), kFullScale) << "every value " << extreme;
    }
}

// An id, slot or token out of range is a programmer error: a debug build stops; a release build skips the call.
TEST(BadInput, OutOfRangeIdIsSkipped) {
    std::unique_ptr<MixerKernel> kernel = test::MasterChain::neutral().build(kRate, kBlock);
#ifdef NDEBUG
    float before = kernel->target(0);
    for (int32_t id : {-1, chain::definition().parameter_count, kMaxParameters, 1 << 30}) {
        kernel->set_target(id, 1.0f);
        kernel->set_parameter_now(id, 1.0f);
    }
    kernel->release(-1, 1);
    kernel->release(kVoiceCapacity, 1);
    std::vector<float> clip(16, .5f);
    Voice voice;
    voice.clip = ClipView{clip.data(), static_cast<int32_t>(clip.size())};
    voice.channels = 1;
    voice.frequency = kRate;
    kernel->start(-1, voice);
    kernel->start(kVoiceCapacity, voice);
    voice.bus = chain::definition().bus_count;
    kernel->start(0, voice);
    EXPECT_FALSE(kernel->voice(0).active) << "a voice on a bus that does not exist";
    EXPECT_EQ(before, kernel->target(0));
    std::vector<float> output(static_cast<size_t>(kBlock) * 2);
    kernel->render(output.data(), kBlock, 2);
    EXPECT_EQ(0.0f, test::peak(output, output, 0));
#else
    EXPECT_DEATH(kernel->set_target(-1, 1.0f), "");
    EXPECT_DEATH(kernel->set_target(chain::definition().parameter_count, 1.0f), "");
#endif
}

// A chain holding a retired effect kind (ParamEq, Compressor, SfxReverb) is a configuration error: a debug build stops; a
// release build's create returns false and keeps the kernel unchanged.
TEST(BadInput, CreateRejectsRetiredEffectKinds) {
    for (EffectKind kind : {EffectKind::ParamEq, EffectKind::Compressor, EffectKind::SfxReverb}) {
        const float initial[] = {0.0f, 1.0f, 1.0f};
        const int32_t slots[] = {2};
        EffectDefinition effect;
        effect.kind = kind;
        effect.parameters = slots;
        effect.parameter_count = 1;
        BusDefinition bus;
        bus.is_output = true;
        bus.volume_parameter = 0;
        bus.pitch_parameter = 1;
        bus.effects = &effect;
        bus.effect_count = 1;
        MixerDefinition definition;
        definition.buses = &bus;
        definition.bus_count = 1;
        definition.initial_values = initial;
        definition.parameter_count = 3;
        auto kernel = std::make_unique<MixerKernel>();
#ifdef NDEBUG
        EXPECT_FALSE(kernel->create(definition)) << "kind " << static_cast<int32_t>(kind);
        effect.kind = EffectKind::Lowpass;
        EXPECT_TRUE(kernel->create(definition)) << "the same chain with a Lowpass";
#else
        EXPECT_DEATH(kernel->create(definition), "");
#endif
    }
}

}  // namespace
}  // namespace zenezing
