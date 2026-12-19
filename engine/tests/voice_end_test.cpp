#include <gtest/gtest.h>

#include <cmath>
#include <memory>
#include <vector>

#include "dsp/distortion.h"
#include "dsp/mixer_kernel.h"
#include "test_signals.h"

namespace zenezing {
namespace {

constexpr int32_t kBlock = 128;
constexpr float kLevel = .5f;
// A hard cut of a constant kLevel steps by kLevel; a voice end must cut that step by at least 40 dB.
constexpr float kMaxEndStep = kLevel * .01f;

// Parameter ids: 0 volume, 1 the output's pitch, 2 the pad's pitch, 3 the Lowpass mix (unread), 4 the Lowpass cutoff,
// 5 Damping (s), 6 Choke (ms), 7–9 Distortion Drive, Tone, Mix.
enum : int32_t { kVolume, kPitch, kPadPitch, kMix, kCutoff, kDamping, kChoke, kDrive, kTone, kDistortionMix, kParameterCount };
// Buses (children first): 0 a pad (open Lowpass, then Distortion; Drive 0 = off), 1 the output.
constexpr int32_t kPadBus = 0, kOutputBus = 1;

std::unique_ptr<MixerKernel> make_kernel(int32_t rate) {
    static const int32_t lowpass_slots[] = {kCutoff};
    static const int32_t distortion_slots[] = {kDrive, kTone, kDistortionMix};
    static const EffectDefinition pad_effects[] = {{EffectKind::Lowpass, lowpass_slots, 1, kMix, false, false},
                                                   {EffectKind::Distortion, distortion_slots, 3, kMix, false, false}};
    float initial[kParameterCount] = {0.0f, 1.0f, 1.0f, 0.0f, 22000.0f, 0.0f, 0.0f, 0.0f, 1.0f, 1.0f};
    BusDefinition buses[2];
    buses[kOutputBus].is_output = true;
    buses[kPadBus].parent = kOutputBus;
    buses[kPadBus].effects = pad_effects;
    buses[kPadBus].effect_count = 2;
    for (BusDefinition& bus : buses) bus.volume_parameter = kVolume;
    buses[kOutputBus].pitch_parameter = kPitch;
    buses[kPadBus].pitch_parameter = kPadPitch;
    MixerDefinition definition;
    definition.buses = buses;
    definition.bus_count = 2;
    definition.initial_values = initial;
    definition.parameter_count = kParameterCount;
    definition.damping = kDamping;
    definition.choke = kChoke;
    auto kernel = std::make_unique<MixerKernel>();
    EXPECT_TRUE(kernel->create(definition));
    kernel->configure(rate, kBlock);
    return kernel;
}

Voice voice_of(const std::vector<float>& clip, int32_t rate, int32_t bus, int32_t token) {
    Voice voice;
    voice.clip = ClipView{clip.data(), static_cast<int32_t>(clip.size())};
    voice.channels = 1;
    voice.frequency = rate;
    voice.bus = bus;
    voice.token = token;
    voice.diagnostic_id = token;
    return voice;
}

std::vector<float> render(MixerKernel& kernel, int32_t frames) {
    std::vector<float> output(static_cast<size_t>(frames) * 2);
    kernel.render(output.data(), frames, 2);
    return output;
}

void append(std::vector<float>& to, const std::vector<float>& part) { to.insert(to.end(), part.begin(), part.end()); }

// Largest frame-to-frame change of the left channel from frame `from` on, the return to silence included.
float max_step(const std::vector<float>& output, int32_t from) {
    float worst = 0.0f;
    for (size_t n = static_cast<size_t>(from) + 1; n < output.size() / 2; n++)
        worst = std::fmax(worst, std::fabs(output[n * 2] - output[(n - 1) * 2]));
    return worst;
}

enum class End { Release, ClipEnd, Choke, Damping };

const char* name(End end) {
    switch (end) {
        case End::Release: return "release";
        case End::ClipEnd: return "clip end";
        case End::Choke: return "choke";
        default: return "damping";
    }
}

class VoiceEndRate : public ::testing::TestWithParam<int32_t> {};

// A constant clip at kLevel ended each way: the output falls to silence as a ramp, and the voice ends.
TEST_P(VoiceEndRate, EveryEndRamps) {
    const int32_t rate = GetParam();
    const int32_t settle = rate / 10;  // past the 1 ms attack
    std::vector<float> clip(static_cast<size_t>(rate), kLevel), silence(static_cast<size_t>(rate), 0.0f);
    for (End end : {End::Release, End::ClipEnd, End::Choke, End::Damping}) {
        std::unique_ptr<MixerKernel> kernel = make_kernel(rate);
        std::vector<float> output;
        if (end == End::Choke) kernel->set_parameter_now(kChoke, 50.0f);
        if (end == End::Damping) kernel->set_parameter_now(kDamping, .3f);
        kernel->start(0, voice_of(clip, rate, kPadBus, 1));
        if (end == End::ClipEnd) {
            append(output, render(*kernel, rate + rate / 10));
        } else {
            append(output, render(*kernel, settle));
            if (end == End::Release) kernel->release(0, 1);
            // A silent second note on a pad chokes the first; its own sound would hide the fade.
            if (end == End::Choke) kernel->start(1, voice_of(silence, rate, kPadBus, 2));
            append(output, render(*kernel, rate / 2));
        }
        EXPECT_FALSE(kernel->voice(0).active) << name(end) << " at " << rate << ": the voice ended";
        EXPECT_EQ(1, kernel->completed(0)) << name(end) << " at " << rate;
        // Sounding before its end (a damped voice already falls: -10 dB at a sixth of its 0.3 s).
        EXPECT_GT(output[static_cast<size_t>(settle / 2) * 2], kLevel * .3f) << name(end) << " at " << rate << ": sounding";
        EXPECT_EQ(0.0f, output[output.size() - 2]) << name(end) << " at " << rate << ": silent at the end";
        EXPECT_LE(max_step(output, settle / 2), kMaxEndStep) << name(end) << " at " << rate;
    }
}

INSTANTIATE_TEST_SUITE_P(Rates, VoiceEndRate, ::testing::Values(44100, 48000, 96000));

// A voice on a bus pitched down an octave reads its clip at half speed and ends with its clip-end fade, not by a cut
// when the source runs out.
TEST(VoiceEnd, HalfPitchVoiceEndsWithTheRamp) {
    constexpr int32_t rate = 48000;
    std::vector<float> clip(static_cast<size_t>(rate / 5), kLevel);  // 0.2 s: 0.4 s at half speed
    std::unique_ptr<MixerKernel> kernel = make_kernel(rate);
    kernel->set_parameter_now(kPadPitch, .5f);
    kernel->start(0, voice_of(clip, rate, kPadBus, 1));
    std::vector<float> output = render(*kernel, rate * 3 / 10);
    EXPECT_TRUE(kernel->voice(0).active) << "still sounding at 0.3 s";
    append(output, render(*kernel, rate / 5));
    EXPECT_FALSE(kernel->voice(0).active) << "ended by 0.5 s";
    EXPECT_EQ(1, kernel->completed(0));
    EXPECT_LE(max_step(output, rate / 20), kMaxEndStep);
}

// A damped voice through Distortion at full Drive: the shaper lifts the quiet end of the decay, so the cut at the
// damping floor must still stay under the voice-end bound.
TEST(VoiceEnd, DampedVoiceThroughFullDistortionEndsWithoutAStep) {
    constexpr int32_t rate = 48000;
    std::vector<float> clip(static_cast<size_t>(rate));
    for (int32_t n = 0; n < rate; n++) clip[n] = kLevel * static_cast<float>(std::sin(2.0 * test::kTestPi * 220.0 * n / rate));
    std::unique_ptr<MixerKernel> kernel = make_kernel(rate);
    kernel->set_parameter_now(kDamping, .3f);
    kernel->set_parameter_now(kDrive, 1.0f);
    Voice voice = voice_of(clip, rate, kPadBus, 1);
    voice.loop = true;
    kernel->start(0, voice);
    std::vector<float> output = render(*kernel, rate / 2);
    EXPECT_FALSE(kernel->voice(0).active) << "ended by its Damping time";
    // The last sounding frame; the step into the silence after it is at most the level of the last millisecond.
    size_t last = 0;
    for (size_t n = 0; n < output.size() / 2; n++)
        if (output[n * 2] != 0.0f) last = n;
    EXPECT_GT(last, static_cast<size_t>(rate / 4)) << "it sounded until near its Damping time";
    float end_step = 0.0f;
    for (size_t n = last + 1 - static_cast<size_t>(rate / 1000); n <= last; n++) end_step = std::fmax(end_step, std::fabs(output[n * 2]));
    RecordProperty("end_step", std::to_string(end_step));
    EXPECT_LE(end_step, kMaxEndStep);
}

// Two notes started in one block with Choke on: the first is choked before it sounds, yet both report an onset, so
// the trace keeps one record per note.
TEST(VoiceEnd, TwoNotesInOneBlockWithChokeKeepBothOnsets) {
    constexpr int32_t rate = 48000;
    std::vector<float> clip(static_cast<size_t>(rate), kLevel);
    std::unique_ptr<MixerKernel> kernel = make_kernel(rate);
    kernel->set_parameter_now(kChoke, 80.0f);
    kernel->start(0, voice_of(clip, rate, kPadBus, 1));
    kernel->start(1, voice_of(clip, rate, kPadBus, 2));
    EXPECT_TRUE(kernel->voice(0).releasing) << "the first note is choked";
    render(*kernel, kBlock);
    DiagnosticOnset first = kernel->take_onset(0), second = kernel->take_onset(1);
    EXPECT_EQ(1, first.id) << "the choked note's onset";
    EXPECT_EQ(2, second.id) << "the second note's onset";
    EXPECT_EQ(0, first.frame_offset) << "at the block it started in";
}

}  // namespace
}  // namespace zenezing
