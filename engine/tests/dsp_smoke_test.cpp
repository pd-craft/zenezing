#include <gtest/gtest.h>

#include <cmath>
#include <memory>
#include <vector>

#include "dsp/mixer_kernel.h"

namespace {

constexpr int32_t kRate = 48000;
constexpr int32_t kBlock = 128;

// One output bus without effects, configured.
std::unique_ptr<zenezing::MixerKernel> plain_kernel() {
    const float initial[] = {0.0f, 1.0f};  // volume 0 dB, pitch 1
    zenezing::BusDefinition bus;
    bus.is_output = true;
    bus.volume_parameter = 0;
    bus.pitch_parameter = 1;
    zenezing::MixerDefinition definition;
    definition.buses = &bus;
    definition.bus_count = 1;
    definition.initial_values = initial;
    definition.parameter_count = 2;
    auto kernel = std::make_unique<zenezing::MixerKernel>();
    EXPECT_TRUE(kernel->create(definition));
    kernel->configure(kRate, kBlock);
    return kernel;
}

// Links the kernel and runs its whole render path once: one voice of a constant clip.
TEST(DspSmoke, RendersAStartedVoice) {
    std::unique_ptr<zenezing::MixerKernel> kernel = plain_kernel();
    std::vector<float> clip(static_cast<size_t>(kRate), .25f);
    zenezing::VoiceStart voice;
    voice.clip = zenezing::ClipView{clip.data(), static_cast<int32_t>(clip.size())};
    voice.channels = 1;
    voice.frequency = kRate;
    kernel->start(0, voice);

    std::vector<float> output(static_cast<size_t>(kBlock) * 2 * 2);
    kernel->render(output.data(), kBlock * 2, 2);
    EXPECT_FLOAT_EQ(output[output.size() - 1], .25f);
    for (float sample : output) EXPECT_TRUE(std::isfinite(sample));
}

// A stream with one channel gets the mean of both sides; one with more gets silence after the second.
TEST(DspSmoke, RendersAnyChannelCount) {
    std::vector<float> clip(static_cast<size_t>(kRate) * 2);
    for (size_t frame = 0; frame < clip.size() / 2; frame++) {
        clip[frame * 2] = .5f;
        clip[frame * 2 + 1] = -.25f;
    }
    zenezing::VoiceStart voice;
    voice.clip = zenezing::ClipView{clip.data(), static_cast<int32_t>(clip.size())};
    voice.channels = 2;
    voice.frequency = kRate;
    auto last_frame = [&voice](int32_t channels) {
        std::unique_ptr<zenezing::MixerKernel> kernel = plain_kernel();
        kernel->start(0, voice);
        std::vector<float> output(static_cast<size_t>(kBlock) * 2 * static_cast<size_t>(channels));
        kernel->render(output.data(), kBlock * 2, channels);
        return std::vector<float>(output.end() - channels, output.end());
    };
    EXPECT_EQ(last_frame(1), (std::vector<float>{.125f}));
    EXPECT_EQ(last_frame(2), (std::vector<float>{.5f, -.25f}));
    EXPECT_EQ(last_frame(3), (std::vector<float>{.5f, -.25f, 0.0f}));
}

}  // namespace
