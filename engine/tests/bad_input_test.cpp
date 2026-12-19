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

// Values far outside every control's range are clamped where the kernel uses them: the output stays finite and at or
// below the safety ceiling, and no read leaves its memory (AddressSanitizer). Range clamping per catalogue row comes
// with the catalogue; this is the kernel's own guard.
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
        EXPECT_LE(test::peak(output, output, 0), kSafetyCeiling * 1.000001f) << "every value " << extreme;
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

// A chain holding a retired effect kind (ParamEq, SfxReverb) is a configuration error: a debug build stops; a
// release build's create returns false and keeps the kernel unchanged.
TEST(BadInput, CreateRejectsRetiredEffectKinds) {
    for (EffectKind kind : {EffectKind::ParamEq, EffectKind::SfxReverb}) {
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
