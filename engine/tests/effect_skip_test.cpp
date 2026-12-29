#include <gtest/gtest.h>

#include <cmath>
#include <cstddef>
#include <memory>
#include <string>
#include <vector>

#include "chain/chain_definition.h"
#include "dsp/denormals.h"
#include "dsp/mixer_kernel.h"
#include "dsp/resonator.h"
#include "kernel_bus.h"
#include "test_signals.h"

namespace zenezing {
namespace {

constexpr int32_t kOnBlocks = 40, kOffBlocks = 20, kSwitchBlocks = 1;
constexpr float kMaxSwitchStep = .01f;
using test::KernelBus;

std::vector<float> interleave(const std::vector<float>& left, const std::vector<float>& right) {
    std::vector<float> result(left.size() * 2);
    for (size_t i = 0; i < left.size(); i++) {
        result[i * 2] = left[i];
        result[i * 2 + 1] = right[i];
    }
    return result;
}

// Runs `blocks` blocks with `slots`; signal = left 0.6 sin 220 Hz, right 0.6 sin 330 Hz (continuous over the phases),
// else silence. `input` and `output`: interleaved stereo.
void phase(KernelBus& bus, const std::vector<float>& slots, bool signal, int32_t blocks, int32_t& frame,
           std::vector<float>& input, std::vector<float>& output) {
    bus.set(slots);
    int32_t count = blocks * KernelBus::kBlock;
    std::vector<float> left(static_cast<size_t>(count)), right(static_cast<size_t>(count));
    for (int32_t i = 0; i < count && signal; i++) {
        left[i] = .6f * static_cast<float>(std::sin(2.0 * test::kTestPi * 220.0 * (frame + i) / KernelBus::kRate));
        right[i] = .6f * static_cast<float>(std::sin(2.0 * test::kTestPi * 330.0 * (frame + i) / KernelBus::kRate));
    }
    input = interleave(left, right);
    bus.process(left.data(), right.data(), 0, count);
    output = interleave(left, right);
    frame += count;
}

// Bit for bit (0 and −0 count as equal): the number of differing samples and the first one.
void exact(const std::vector<float>& expected, const std::vector<float>& actual, const std::string& label) {
    int32_t differing = 0, first = -1;
    for (size_t i = 0; i < expected.size(); i++)
        if (expected[i] != actual[i]) {
            differing++;
            if (first < 0) first = static_cast<int32_t>(i);
        }
    EXPECT_EQ(0, differing) << label << " (first at sample " << first << ")";
}

// Each kind through the kernel's per-effect path: on (signal) → off (signal: the input bit for bit) → off (silence) →
// back on (silence: exactly 0, so nothing from before the skip returns) → off (signal) → on (signal: the first frame
// within kMaxSwitchStep of the input, so the switch itself adds no jump). `switch_on` is the effect's full amount where
// the kernel fades it in itself (Distortion: Mix ramp) or primes its filters (Lo-Fi), else a tiny amount: an added wet
// appears at once, as its amount steps per block.
void skip_resume(EffectKind kind, const char* name, const std::vector<float>& on, const std::vector<float>& off,
                 const std::vector<float>& resume, const std::vector<float>& switch_on) {
    KernelBus bus(kind, on);
    int32_t frame = 0;
    std::vector<float> input, output;
    std::string label = name;
    phase(bus, on, true, kOnBlocks, frame, input, output);
    phase(bus, off, true, kOffBlocks, frame, input, output);
    exact(input, output, label + " off: not the input bit for bit");
    phase(bus, off, false, kOffBlocks, frame, input, output);
    exact(input, output, label + " off on silence: not silent");
    phase(bus, resume, false, kOffBlocks, frame, input, output);
    exact(input, output, label + " back on after silence: a stale tail");
    phase(bus, off, true, kOffBlocks, frame, input, output);
    exact(input, output, label + " off again: not the input bit for bit");
    phase(bus, switch_on, true, kSwitchBlocks, frame, input, output);
    EXPECT_NEAR(input[0], output[0], kMaxSwitchStep) << label << " switch on: step at the first frame, left";
    EXPECT_NEAR(input[1], output[1], kMaxSwitchStep) << label << " switch on: step at the first frame, right";
}

TEST(EffectSkip, DistortionSkipAndResume) {
    skip_resume(EffectKind::Distortion, "Distortion", {.5f, .5f, 1.0f}, {0.0f, .5f, 1.0f}, {.5f, .5f, 1.0f},
                {.5f, .5f, 1.0f});
}

TEST(EffectSkip, DistortionMixZeroSkips) {
    skip_resume(EffectKind::Distortion, "Distortion", {.5f, .5f, 1.0f}, {.5f, .5f, 0.0f}, {.5f, .5f, 1.0f},
                {.5f, .5f, 1.0f});
}

TEST(EffectSkip, EchoSkipAndResume) {
    // Delay 50 ms, Feedback 0.9, Dry 1, Wet, Tone 0.5, Mode Tape (wow on).
    auto echo = [](float wet) { return std::vector<float>{50.0f, .9f, 1.0f, wet, .5f, 0.0f}; };
    skip_resume(EffectKind::Echo, "Echo", echo(1.0f), echo(0.0f), echo(1.0f), echo(1e-3f));
}

TEST(EffectSkip, ChorusSkipAndResume) {
    // Rate 0.8 Hz, Depth 0.5, Mix.
    auto chorus = [](float mix) { return std::vector<float>{.8f, .5f, mix}; };
    skip_resume(EffectKind::Chorus, "Chorus", chorus(1.0f), chorus(0.0f), chorus(1.0f), chorus(1e-3f));
}

TEST(EffectSkip, ResonatorSkipAndResume) {
    // Amount, Decay 4 s, two resonators at the signal's pitches (220 and 330 Hz), the rest untuned.
    auto resonator = [](float amount) {
        std::vector<float> slots(kResonatorTuneSlot + kResonatorCount, 0.0f);
        slots[kResonatorAmountSlot] = amount;
        slots[kResonatorDecaySlot] = 4.0f;
        slots[kResonatorTuneSlot] = 220.0f;
        slots[kResonatorTuneSlot + 1] = 330.0f;
        return slots;
    };
    skip_resume(EffectKind::Resonator, "Resonator", resonator(1.0f), resonator(0.0f), resonator(1.0f), resonator(1e-3f));
}

TEST(EffectSkip, ReverbSkipAndResume) {
    // Size 0.5, Decay 4 s, Pre-delay 20 ms, Tone 1, Mix, Freeze off, Shimmer 0.5.
    auto reverb = [](float mix) { return std::vector<float>{.5f, 4.0f, 20.0f, 1.0f, mix, 0.0f, .5f}; };
    skip_resume(EffectKind::Reverb, "Reverb", reverb(1.0f), reverb(0.0f), reverb(1.0f), reverb(1e-3f));
}

TEST(EffectSkip, LoFiSkipAndResume) {
    // Slot 0 unread (Wobble acts on the voices), Noise, Tone. Off = Noise 0 and Tone 1; back on from silence without
    // hiss; the switch with Tone just below 1.
    skip_resume(EffectKind::LoFi, "LoFi", {0.0f, .5f, .5f}, {0.0f, 0.0f, 1.0f}, {0.0f, 0.0f, .5f}, {0.0f, 0.0f, .999f});
}

// The chain's effect index of pad bus `pad`'s Lowpass.
int32_t pad_lowpass(int32_t pad) {
    const MixerDefinition& definition = chain::definition();
    int32_t index = 0;
    for (int32_t b = 0; b < pad; b++) index += definition.buses[b].effect_count;
    for (int32_t e = 0; e < definition.buses[pad].effect_count; e++)
        if (definition.buses[pad].effects[e].kind == EffectKind::Lowpass) return index + e;
    ADD_FAILURE() << "pad bus " << pad << " holds no Lowpass";
    return 0;
}

// A pad bus no voice feeds is skipped once its last block stayed below the silence level, its Filter and Distortion
// on or not: a note's tail rings out first, a bus never fed skips from the start, and a new note resumes the bus.
TEST(EffectSkip, SilentPadBusSkipsAfterItsTail) {
    constexpr int32_t kRate = KernelBus::kRate, kBlock = KernelBus::kBlock, kLimit = 2000;
    flush_denormals();  // as the engine does: the tail falls into the subnormal range
    std::unique_ptr<MixerKernel> kernel = std::make_unique<MixerKernel>();
    ASSERT_TRUE(kernel->create(chain::definition()));
    kernel->configure(kRate, kBlock);
    auto set = [&kernel](chain::EngineParameter parameter, int32_t lane, float value) {
        kernel->set_parameter_now(chain::kernel_parameter(static_cast<int32_t>(parameter), lane), value);
    };
    for (int32_t lane = 0; lane < 2; lane++) {
        set(chain::EngineParameter::FilterCutoff, lane, 800.0f);   // on: below the Lowpass skip
        set(chain::EngineParameter::FilterResonance, lane, 4.0f);  // a ringing tail
        set(chain::EngineParameter::DistortionDrive, lane, .5f);
    }
    std::vector<float> clip(static_cast<size_t>(kRate / 20));
    for (size_t n = 0; n < clip.size(); n++)
        clip[n] = .5f * static_cast<float>(std::sin(2.0 * test::kTestPi * 220.0 * static_cast<double>(n) / kRate));
    VoiceStart voice;
    voice.clip = ClipView{clip.data(), static_cast<int32_t>(clip.size())};
    voice.channels = 1;
    voice.frequency = kRate;
    voice.end_frames = static_cast<int32_t>(clip.size());
    voice.bus = 0;
    std::vector<float> output(static_cast<size_t>(kBlock) * 2);
    auto block_peak = [&kernel, &output]() {
        kernel->render(output.data(), kBlock, 2);
        float worst = 0.0f;
        for (float sample : output) worst = std::fmax(worst, std::fabs(sample));
        return worst;
    };

    kernel->start(0, voice);
    EXPECT_GT(block_peak(), 0.0f);
    EXPECT_EQ(0, kernel->effect_state(pad_lowpass(0)).cleared);  // fed: runs
    EXPECT_NE(0, kernel->effect_state(pad_lowpass(1)).cleared);  // never fed: skipped, though on
    for (int32_t blocks = 0; kernel->active_voices() > 0 && blocks < kLimit; blocks++) block_peak();
    ASSERT_EQ(0, kernel->active_voices());

    float tail = 0.0f;
    int32_t tail_blocks = 0;
    for (; kernel->effect_state(pad_lowpass(0)).cleared == 0 && tail_blocks < kLimit; tail_blocks++)
        tail = std::fmax(tail, block_peak());
    EXPECT_LT(tail_blocks, kLimit) << "the bus never went silent";
    EXPECT_GT(tail, 1e-4f) << "no tail rang out before the skip";

    kernel->start(0, voice);
    EXPECT_GT(block_peak(), 0.0f);
    EXPECT_EQ(0, kernel->effect_state(pad_lowpass(0)).cleared);  // fed again: runs
}

// A note on a pad bus back from the silent skip: the same samples as the same note on a kernel where a silent voice in
// another slot kept the bus fed (never skipped). A Distortion back as from a switch would fade in from dry: 0.26 off
// (host, 2026-12-29). The filters show nothing here: a voice's first frame is always 0, and primed to that a filter is at
// rest too; the next test covers them.
TEST(EffectSkip, SilentPadBusResumesFromRest) {
    constexpr int32_t kRate = KernelBus::kRate, kBlock = KernelBus::kBlock, kLimit = 2000, kNoteBlocks = 20;
    flush_denormals();  // as the engine does: the tail falls into the subnormal range
    auto make = []() {
        std::unique_ptr<MixerKernel> kernel = std::make_unique<MixerKernel>();
        EXPECT_TRUE(kernel->create(chain::definition()));
        kernel->configure(kRate, kBlock);
        for (int32_t lane = 0; lane < 2; lane++) {
            kernel->set_parameter_now(
                chain::kernel_parameter(static_cast<int32_t>(chain::EngineParameter::FilterCutoff), lane), 800.0f);
            kernel->set_parameter_now(
                chain::kernel_parameter(static_cast<int32_t>(chain::EngineParameter::FilterResonance), lane), 4.0f);
            kernel->set_parameter_now(
                chain::kernel_parameter(static_cast<int32_t>(chain::EngineParameter::DistortionDrive), lane), .5f);
        }
        return kernel;
    };
    std::vector<float> note(static_cast<size_t>(kRate / 20));
    for (size_t n = 0; n < note.size(); n++)
        note[n] = .5f * static_cast<float>(std::cos(2.0 * test::kTestPi * 220.0 * static_cast<double>(n) / kRate));
    std::vector<float> silence(static_cast<size_t>(kLimit + kNoteBlocks) * kBlock);
    auto voice = [](const std::vector<float>& clip) {
        VoiceStart v;
        v.clip = ClipView{clip.data(), static_cast<int32_t>(clip.size())};
        v.channels = 1;
        v.frequency = kRate;
        v.end_frames = static_cast<int32_t>(clip.size());
        v.bus = 0;
        return v;
    };
    std::unique_ptr<MixerKernel> skipped = make(), kept = make();
    std::vector<float> out_skipped(static_cast<size_t>(kBlock) * 2), out_kept(out_skipped.size());
    skipped->start(0, voice(note));
    kept->start(0, voice(note));
    kept->start(1, voice(silence));
    int32_t blocks = 0;
    for (; skipped->effect_state(pad_lowpass(0)).cleared == 0 && blocks < kLimit; blocks++) {
        skipped->render(out_skipped.data(), kBlock, 2);
        kept->render(out_kept.data(), kBlock, 2);
    }
    ASSERT_LT(blocks, kLimit) << "the bus never went silent";
    ASSERT_EQ(0, kept->effect_state(pad_lowpass(0)).cleared) << "the silent voice let the bus skip";

    skipped->start(0, voice(note));
    kept->start(0, voice(note));
    float worst = 0.0f;
    for (int32_t block = 0; block < kNoteBlocks; block++) {
        skipped->render(out_skipped.data(), kBlock, 2);
        kept->render(out_kept.data(), kBlock, 2);
        for (size_t i = 0; i < out_kept.size(); i++) worst = std::fmax(worst, std::fabs(out_skipped[i] - out_kept[i]));
    }
    EXPECT_LT(worst, 1e-5f);
}

// Each effect with a filter, on a pad bus of its own: used, then skipped by a silent block, it takes an input that starts
// at 0.5 bit for bit as a fresh kernel does. The effect is run on the bus's buffer, as no voice starts above 0.
TEST(EffectSkip, EveryFilterIsAtRestAfterASilentPadBus) {
    constexpr int32_t kRate = KernelBus::kRate, kBlock = KernelBus::kBlock, kFirstSlot = 2;
    struct Case {
        const char* name;
        EffectKind kind;
        std::vector<float> slots;
    };
    const Case cases[] = {{"Lowpass", EffectKind::Lowpass, {800.0f, 4.0f}},
                          {"Distortion", EffectKind::Distortion, {.5f, .5f, 1.0f}},
                          {"Lo-Fi", EffectKind::LoFi, {0.0f, 0.0f, .5f}}};
    // One block of a steady `level` through the pad bus's effect.
    auto play = [](MixerKernel& kernel, float level) {
        float* bus = kernel.bus_buffer(0);
        for (int32_t i = 0; i < kBlock * 2; i++) bus[i] = level;
        kernel.process_effect(0, 0, kBlock);
        return std::vector<float>(bus, bus + static_cast<ptrdiff_t>(kBlock) * 2);
    };
    for (const Case& c : cases) {
        std::vector<float> initial = {0.0f, 1.0f};  // volume (dB), pitch
        std::vector<int32_t> ids;
        for (float value : c.slots) {
            ids.push_back(kFirstSlot + static_cast<int32_t>(ids.size()));
            initial.push_back(value);
        }
        const EffectDefinition effect{c.kind, ids.data(), static_cast<int32_t>(ids.size())};
        BusDefinition buses[2];
        for (BusDefinition& bus : buses) {
            bus.volume_parameter = 0;
            bus.pitch_parameter = 1;
        }
        buses[0].parent = 1;
        buses[0].pad = true;
        buses[0].effects = &effect;
        buses[0].effect_count = 1;
        buses[1].is_output = true;
        MixerDefinition definition;
        definition.buses = buses;
        definition.bus_count = 2;
        definition.initial_values = initial.data();
        definition.parameter_count = static_cast<int32_t>(initial.size());
        MixerKernel fresh, used;
        for (MixerKernel* kernel : {&fresh, &used}) {
            ASSERT_TRUE(kernel->create(definition));
            kernel->configure(kRate, kBlock);
        }
        play(used, -.6f);
        std::vector<float> silent(static_cast<size_t>(kBlock) * 2);
        used.render(silent.data(), kBlock, 2);
        EXPECT_NE(0, used.effect_state(0).cleared) << c.name << ": not skipped";
        exact(play(fresh, .5f), play(used, .5f), c.name);
    }
}

}  // namespace
}  // namespace zenezing
